package io.github.kevin.codify.arch;

import com.tngtech.archunit.core.domain.JavaMethod;
import com.tngtech.archunit.core.domain.JavaMethodCall;
import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchCondition;
import com.tngtech.archunit.lang.ArchRule;
import com.tngtech.archunit.lang.ConditionEvents;
import com.tngtech.archunit.lang.SimpleConditionEvent;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.springframework.stereotype.Component;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.methods;

@AnalyzeClasses(packages = "io.github.kevin.codify", importOptions = ImportOption.DoNotIncludeTests.class)
class TransactionalBoundaryArchTest {

    private static final Set<String> WRITE_CALLS = Set.of(
            "insert", "insertBatch", "updateById", "update", "deleteById", "deleteByIds", "delete", "deleteBatchIds", "save", "saveBatch", "consumeIfActive");
    private static final Set<String> READ_CALLS = Set.of(
            "selectById", "selectList", "selectOne", "selectCount", "selectPage", "selectMaps",
            "selectBatchIds", "selectObjs", "selectPending", "listVisible", "query");
    private static final Set<String> REMOTE_HTTP_OWNERS = Set.of(
            "org.springframework.web.client.RestTemplate",
            "org.springframework.web.reactive.function.client.WebClient",
            "java.net.http.HttpClient");
    private static final Set<String> REMOTE_HTTP_CALLS = Set.of(
            "getForObject", "getForEntity", "postForObject", "postForEntity", "exchange",
            "execute", "retrieve", "send");
    private static final Set<String> REMOTE_STORAGE_CALLS = Set.of("putObject", "getObject");

    @ArchTest
    static final ArchRule transactionalServiceMethodsMustNotCallRemoteIo =
            methods().that().areDeclaredInClassesThat().areAnnotatedWith(Service.class)
                    .and().areAnnotatedWith(Transactional.class)
                    .should(notCallRemoteIo())
                    .because("事务内禁止远程 HTTP 与对象存储调用，避免数据库连接与锁跨越网络等待");

    @ArchTest
    static final ArchRule databaseMethodsMustDeclareMethodLevelTransactions =
            methods().that().arePublic()
                    .and().areDeclaredInClassesThat().areAnnotatedWith(Service.class)
                    .should(declareMatchingTransaction())
                    .because("写操作必须显式事务，纯数据库查询必须显式只读事务，禁止类级一刀切");

    private static ArchCondition<JavaMethod> notCallRemoteIo() {
        return new ArchCondition<>("事务方法不得直接调用远程 HTTP 或对象存储") {
            @Override
            public void check(JavaMethod method, ConditionEvents events) {
                List<JavaMethodCall> remoteCalls = remoteIoCalls(method, new HashSet<>(), 0);
                remoteCalls.forEach(call -> events.add(SimpleConditionEvent.violated(method,
                        method.getFullName() + " 在事务内调用远程 IO: "
                                + call.getTargetOwner().getFullName() + "#" + call.getTarget().getName())));
                if (remoteCalls.isEmpty()) {
                    events.add(SimpleConditionEvent.satisfied(method, "事务方法无直接远程 IO 调用"));
                }
            }
        };
    }

    private static List<JavaMethodCall> remoteIoCalls(JavaMethod method, Set<JavaMethod> visited, int depth) {
        if (depth > 4 || !visited.add(method)) {
            return List.of();
        }
        return method.getMethodCallsFromSelf().stream()
                .flatMap(call -> {
                    if (isRemoteIoCall(call)) {
                        return java.util.stream.Stream.of(call);
                    }
                    if (!call.getTargetOwner().getPackageName().startsWith("io.github.kevin.codify")
                            || !isSpringBean(call.getTargetOwner())) {
                        return java.util.stream.Stream.empty();
                    }
                    return call.getTarget().resolveMember()
                            .map(target -> remoteIoCalls(target, visited, depth + 1))
                            .orElseGet(List::of)
                            .stream();
                })
                .toList();
    }

    private static boolean isSpringBean(com.tngtech.archunit.core.domain.JavaClass owner) {
        return owner.isAnnotatedWith(Service.class) || owner.isAnnotatedWith(Component.class);
    }

    private static boolean isRemoteIoCall(JavaMethodCall call) {
        return REMOTE_HTTP_OWNERS.contains(call.getTargetOwner().getName())
                && REMOTE_HTTP_CALLS.contains(call.getTarget().getName())
                || "io.minio.MinioClient".equals(call.getTargetOwner().getName())
                && REMOTE_STORAGE_CALLS.contains(call.getTarget().getName());
    }

    private static boolean isPersistenceCall(JavaMethodCall call) {
        String ownerPackage = call.getTargetOwner().getPackageName();
        return ownerPackage.startsWith("io.github.kevin.codify.mapper")
                || ownerPackage.equals("com.baomidou.mybatisplus.core.mapper")
                || call.getTargetOwner().getName().equals("org.springframework.jdbc.core.JdbcTemplate");
    }

    private static boolean isWriteTransaction(JavaMethodCall call) {
        return call.getTargetOwner().getMethods().stream()
                .filter(method -> method.getName().equals(call.getTarget().getName())
                        && method.isAnnotatedWith(Transactional.class))
                .map(method -> method.getAnnotationOfType(Transactional.class))
                .anyMatch(transaction -> transaction != null && !transaction.readOnly());
    }

    private static ArchCondition<JavaMethod> declareMatchingTransaction() {
        return new ArchCondition<>("方法级事务与数据库操作匹配") {
            @Override
            public void check(JavaMethod method, ConditionEvents events) {
                List<JavaMethodCall> databaseCalls = method.getMethodCallsFromSelf().stream()
                        .filter(TransactionalBoundaryArchTest::isPersistenceCall)
                        .toList();
                if (databaseCalls.isEmpty()) {
                    events.add(SimpleConditionEvent.satisfied(method, "无直接数据库操作"));
                    return;
                }
                boolean writes = databaseCalls.stream().anyMatch(call ->
                        WRITE_CALLS.contains(call.getTarget().getName()))
                        || method.getMethodCallsFromSelf().stream().anyMatch(TransactionalBoundaryArchTest::isWriteTransaction);
                boolean reads = databaseCalls.stream().anyMatch(call -> READ_CALLS.contains(call.getTarget().getName()));
                if (!method.isAnnotatedWith(Transactional.class)) {
                    events.add(SimpleConditionEvent.violated(method,
                            method.getFullName() + " 缺少方法级 @Transactional"));
                    return;
                }
                Transactional transaction = method.getAnnotationOfType(Transactional.class);
                if (writes && transaction.readOnly()) {
                    events.add(SimpleConditionEvent.violated(method,
                            method.getFullName() + " 写数据库却声明为 readOnly=true"));
                } else if (!writes && !transaction.readOnly()) {
                    events.add(SimpleConditionEvent.violated(method,
                            method.getFullName() + " 纯查询应声明 readOnly=true"));
                } else {
                    events.add(SimpleConditionEvent.satisfied(method, "事务边界匹配"));
                }
            }
        };
    }
}
