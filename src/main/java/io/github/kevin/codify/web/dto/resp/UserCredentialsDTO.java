package io.github.kevin.codify.web.dto.resp;

import lombok.Getter;

/** Internal authentication projection; never serialize as an API response. */
@Getter
public class UserCredentialsDTO {
    private final Long id;
    private final String username;
    private final String nickname;
    private final Integer status;
    private final String passwordEnc;

    public UserCredentialsDTO(Long id, String username, String nickname,
                              Integer status, String passwordEnc) {
        this.id = id;
        this.username = username;
        this.nickname = nickname;
        this.status = status;
        this.passwordEnc = passwordEnc;
    }
}
