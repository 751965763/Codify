<#assign hasStatus = false>
<#assign strCols = []>
<#list cols as col>
<#if (col.javaName == "status") && (col.javaType == "Integer")><#assign hasStatus = true></#if>
<#if col.javaType == "String"><#assign strCols = strCols + [col]></#if>
</#list>package ${names.rootPackage}.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import io.github.kevin.codify.common.PageResult;
import io.github.kevin.codify.converter.${names.pascalName}ConvertMapper;
import io.github.kevin.codify.entity.${names.pascalName};
import ${names.rootPackage}.mapper.${names.pascalName}Mapper;
import io.github.kevin.codify.service.${names.pascalName}Service;
import io.github.kevin.codify.service.base.AbstractCrudService;
import io.github.kevin.codify.web.dto.req.${names.pascalName}CreateRequest;
import io.github.kevin.codify.web.dto.req.${names.pascalName}UpdateRequest;
import io.github.kevin.codify.web.dto.resp.${names.pascalName}DTO;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ${names.pascalName}ServiceImpl
        extends AbstractCrudService<${names.pascalName}, ${names.pascalName}DTO, ${names.pascalName}CreateRequest, ${names.pascalName}UpdateRequest>
        implements ${names.pascalName}Service {

    private final ${names.pascalName}ConvertMapper convertMapper;

    public ${names.pascalName}ServiceImpl(
            ${names.pascalName}Mapper baseMapper, ${names.pascalName}ConvertMapper convertMapper) {
        super(baseMapper);
        this.convertMapper = convertMapper;
    }

    @Override
    protected String resourceName() {
        return "${esc.javaString(names.menuName)}";
    }

    @Override
    protected ${names.pascalName}DTO toDTO(${names.pascalName} entity) {
        return convertMapper.toDTO(entity);
    }

    @Override
    protected ${names.pascalName} toCreateEntity(${names.pascalName}CreateRequest request) {
        ${names.pascalName} entity = convertMapper.toEntity(request);
<#if hasStatus>        if (entity.getStatus() == null) {
            entity.setStatus(1);
        }
</#if>        return entity;
    }

    @Override
    protected void applyUpdate(${names.pascalName}UpdateRequest request, ${names.pascalName} entity) {
        convertMapper.applyUpdate(request, entity);
    }

    @Override
    @Transactional(readOnly = true)
    public PageResult<${names.pascalName}DTO> page(String keyword, long current, long size) {
        LambdaQueryWrapper<${names.pascalName}> wrapper = new LambdaQueryWrapper<>();
<#if (strCols?size > 0)>        if (keyword != null && !keyword.isBlank()) {
            wrapper.and(w -> w<#list strCols as col><#if (col_index > 0)>.or()</#if>.like(${names.pascalName}::get${col.javaName?cap_first}, keyword)</#list>);
        }
</#if>        wrapper.orderByDesc(${names.pascalName}::get${pk.javaName?cap_first});
        IPage<${names.pascalName}> entityPage = page(current, size, wrapper);
        return PageResult.of(entityPage.convert(this::toDTO));
    }

    @Override
    @Transactional(readOnly = true)
    public List<${names.pascalName}DTO> list() {
        List<${names.pascalName}> all = baseMapper.selectList(
                new LambdaQueryWrapper<${names.pascalName}>().orderByDesc(${names.pascalName}::get${pk.javaName?cap_first}));
        return toDTOList(all);
    }
}
