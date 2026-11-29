package io.github.kevin.codify.workspace;

import io.github.kevin.codify.web.dto.resp.ShareAccessDTO;
import io.github.kevin.codify.web.dto.resp.ShareArchiveDTO;
import io.github.kevin.codify.web.dto.resp.ShareCommentDTO;
import io.github.kevin.codify.web.dto.resp.ShareFileContentDTO;
import java.io.IOException;
import java.util.List;

/** DTO-only boundary for gated share viewing. */
public interface ShareFacadeService {
    ShareAccessDTO access(String shortCode, String password) throws IOException;

    ShareFileContentDTO file(String shortCode, String path) throws IOException;

    ShareArchiveDTO archive(String shortCode) throws IOException;

    List<ShareCommentDTO> comments(String shortCode) throws IOException;
}
