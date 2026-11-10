package [( ${names.packageName} )];

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import io.github.kevin.shellforge.service.base.AbstractCrudService;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class [( ${names.pascalName} )]ServiceImpl
        extends AbstractCrudService<[( ${names.pascalName} )], [( ${names.pascalName} )]DTO, [( ${names.pascalName} )]CreateRequest, [( ${names.pascalName} )]UpdateRequest>
        implements [( ${names.pascalName} )]Service {

    private final [( ${names.pascalName} )]ConvertMapper convertMapper;

    @Override
    protected String resourceName() {
        return "[( ${names.menuName} )]";
    }

    @Override
    protected [( ${names.pascalName} )]DTO toDTO([( ${names.pascalName} )] entity) {
        return convertMapper.toDTO(entity);
    }

    @Override
    protected [( ${names.pascalName} )] toCreateEntity([( ${names.pascalName} )]CreateRequest request) {
        [( ${names.pascalName} )] e = convertMapper.toEntity(request);
        <th:block th:if="${#lists.size(meta.columns.?[javaName == 'status']) > 0}">        if (e.getStatus() == null) e.setStatus(1);</th:block>
        return e;
    }

    @Override
    protected void applyUpdate([( ${names.pascalName} )]UpdateRequest request, [( ${names.pascalName} )] entity) {
        convertMapper.applyUpdate(request, entity);
    }

    @Override
    @Transactional(readOnly = true)
    public IPage<[( ${names.pascalName} )]DTO> page(String keyword, long current, long size) {
        LambdaQueryWrapper<[( ${names.pascalName} )]> wrapper = new LambdaQueryWrapper<>();
        <th:block th:if="${!#lists.isEmpty(cols.?[javaType == 'String'])}">
        if (keyword != null && !keyword.isBlank()) {
            wrapper.and(w -> w
            <th:block th:each="col,iter : ${cols.?[javaType == 'String']}"><th:block th:if="${!iter.first}">.or()</th:block>.like([(${names.pascalName})]::get<th:block th:utext="${#strings.capitalize(col.javaName)}"/>, keyword)</th:block>
            );
        }
        </th:block>
        wrapper.orderByDesc([(${names.pascalName})]::get[(${#strings.capitalize(pk.javaName)})]);
        IPage<[( ${names.pascalName} )]> pg = baseMapper.selectPage(new Page<>(current, size), wrapper);
        List<[( ${names.pascalName} )]DTO> records = pg.getRecords().stream().map(this::toDTO).toList();
        IPage<[( ${names.pascalName} )]DTO> result = new Page<>(current, size, pg.getTotal());
        result.setRecords(records);
        return result;
    }

    @Override
    @Transactional(readOnly = true)
    public List<[( ${names.pascalName} )]DTO> list() {
        List<[( ${names.pascalName} )]> all = baseMapper.selectList(
                new LambdaQueryWrapper<[( ${names.pascalName} )]>().orderByDesc([(${names.pascalName})]::get[(${#strings.capitalize(pk.javaName)})]));
        return all.stream().map(this::toDTO).toList();
    }
}
