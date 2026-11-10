package [( ${names.packageName} )];

import com.baomidou.mybatisplus.core.metadata.IPage;
import java.util.List;

public interface [( ${names.pascalName} )]Service {

    IPage<[( ${names.pascalName} )]DTO> page(String keyword, long current, long size);

    List<[( ${names.pascalName} )]DTO> list();

    [( ${names.pascalName} )]DTO create([( ${names.pascalName} )]CreateRequest request);

    [( ${names.pascalName} )]DTO update(Long id, [( ${names.pascalName} )]UpdateRequest request);

    void delete(Long id);
}
