package io.github.kevin.codify.arch;

import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;

@AnalyzeClasses(packages = "io.github.kevin.codify", importOptions = ImportOption.DoNotIncludeTests.class)
class DtoLayeringArchTest {

    private static final String DTO = "io.github.kevin.codify.web.dto";
    private static final String DTO_REQ = DTO + ".req";
    private static final String DTO_RESP = DTO + ".resp";
    private static final String DTO_QUERY = DTO + ".query";

    @ArchTest
    static final ArchRule dtoClassesLiveInReqRespOrQuery =
            classes().that().resideInAPackage(DTO + "..")
                    .should().resideInAnyPackage(DTO_REQ + "..", DTO_RESP + "..", DTO_QUERY + "..")
                    .because("web.dto 根包不放类，独立模型只能位于 req、resp 或 query 子包");

    @ArchTest
    static final ArchRule requestObjectsLiveInReqPackage =
            classes().that().resideInAPackage(DTO + "..")
                    .and().haveSimpleNameEndingWith("Request")
                    .should().resideInAPackage(DTO_REQ + "..")
                    .because("请求参数统一放 web.dto.req");

    @ArchTest
    static final ArchRule legacyRequestItemsLiveInReqPackage =
            classes().that().haveSimpleName("BrowserErrorItem")
                    .or().haveSimpleName("UserImportRow")
                    .and().resideInAPackage(DTO + "..")
                    .should().resideInAPackage(DTO_REQ + "..")
                    .because("无 Request 后缀的批量入参成员也属于请求模型");

    @ArchTest
    static final ArchRule responseObjectsLiveInRespPackage =
            classes().that().haveSimpleNameEndingWith("DTO")
                    .or().haveSimpleNameEndingWith("VO")
                    .or().haveSimpleNameEndingWith("Result")
                    .and().resideInAPackage(DTO + "..")
                    .should().resideInAPackage(DTO_RESP + "..")
                    .because("响应 DTO、VO 与结果对象统一放 web.dto.resp");

    @ArchTest
    static final ArchRule legacyResponseViewsLiveInRespPackage =
            classes().that().haveSimpleName("MenuNode")
                    .or().haveSimpleName("UserInfo")
                    .and().resideInAPackage(DTO + "..")
                    .should().resideInAPackage(DTO_RESP + "..")
                    .because("无 DTO/VO 后缀的响应视图仍属于 resp");

    @ArchTest
    static final ArchRule queryObjectsLiveInQueryPackage =
            classes().that().resideInAPackage(DTO + "..")
                    .and().haveSimpleNameEndingWith("Query")
                    .should().resideInAPackage(DTO_QUERY + "..")
                    .because("分页与筛选 Query 统一放 web.dto.query");

    // Service 公共接口可以合法使用 req/resp DTO；这里只约束 DTO 自身的包归属，不扩大服务层边界。
}
