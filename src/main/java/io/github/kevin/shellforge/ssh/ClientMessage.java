package io.github.kevin.shellforge.ssh;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.databind.ObjectMapper;

/**
 * 客户端→服务端 WebSocket 消息（JSON 解析）。
 *
 * <p>协议：
 * <ul>
 *   <li>{@code {type:"input", data:"..."}}</li>
 *   <li>{@code {type:"resize", cols:120, rows:30}}</li>
 *   <li>{@code {type:"connect", host, port, username, authType, password, privateKey, passphrase}}
 *       —— ad-hoc 模式首条消息，携带内联凭据</li>
 * </ul>
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public class ClientMessage {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private String type;
    private String data;
    private Integer cols;
    private Integer rows;

    // ad-hoc connect 内联凭据字段
    private String host;
    private Integer port;
    private String username;
    private String authType;
    private String password;
    private String privateKey;
    private String passphrase;

    public static ClientMessage parse(String text) throws Exception {
        return MAPPER.readValue(text, ClientMessage.class);
    }

    public String getType() {
        return type;
    }

    public void setType(String type) {
        this.type = type;
    }

    public String getData() {
        return data;
    }

    public void setData(String data) {
        this.data = data;
    }

    public Integer getCols() {
        return cols;
    }

    public void setCols(Integer cols) {
        this.cols = cols;
    }

    public Integer getRows() {
        return rows;
    }

    public void setRows(Integer rows) {
        this.rows = rows;
    }

    public String getHost() {
        return host;
    }

    public void setHost(String host) {
        this.host = host;
    }

    public Integer getPort() {
        return port;
    }

    public void setPort(Integer port) {
        this.port = port;
    }

    public String getUsername() {
        return username;
    }

    public void setUsername(String username) {
        this.username = username;
    }

    public String getAuthType() {
        return authType;
    }

    public void setAuthType(String authType) {
        this.authType = authType;
    }

    public String getPassword() {
        return password;
    }

    public void setPassword(String password) {
        this.password = password;
    }

    public String getPrivateKey() {
        return privateKey;
    }

    public void setPrivateKey(String privateKey) {
        this.privateKey = privateKey;
    }

    public String getPassphrase() {
        return passphrase;
    }

    public void setPassphrase(String passphrase) {
        this.passphrase = passphrase;
    }
}
