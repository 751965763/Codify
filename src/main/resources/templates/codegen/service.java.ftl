package ${names.rootPackage}.service;

import io.github.kevin.codify.common.PageResult;
import io.github.kevin.codify.web.dto.req.${names.pascalName}CreateRequest;
import io.github.kevin.codify.web.dto.req.${names.pascalName}UpdateRequest;
import io.github.kevin.codify.web.dto.resp.${names.pascalName}DTO;
import java.util.List;

public interface ${names.pascalName}Service {

    PageResult<${names.pascalName}DTO> page(String keyword, long current, long size);

    List<${names.pascalName}DTO> list();

    ${names.pascalName}DTO create(${names.pascalName}CreateRequest request);

    ${names.pascalName}DTO update(Long id, ${names.pascalName}UpdateRequest request);

    void delete(Long id);
}
