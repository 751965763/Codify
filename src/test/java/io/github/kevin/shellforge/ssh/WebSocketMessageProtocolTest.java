package io.github.kevin.shellforge.ssh;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * WebSocket 消息协议测试：客户端消息与服务端消息经 Jackson 序列化/反序列化后，
 * JSON 字段名须与约定协议一致。
 *
 * <p>约定：
 * <ul>
 *   <li>客户端：{@code {type:"input", data}} / {@code {type:"resize", cols, rows}}</li>
 *   <li>服务端：{@code {type:"status", state, message}} / {@code {type:"output", data}} / {@code {type:"error", message}}</li>
 * </ul>
 *
 * <p>注意：断言基于 JsonNode 读取字段名，避免 Jackson 默认包含 null 字段导致的精确字符串比较脆弱性。
 */
@DisplayName("WebSocket 消息协议（JSON 字段名）")
class WebSocketMessageProtocolTest {

    private final ObjectMapper mapper = new ObjectMapper();

    @Test
    @DisplayName("ClientMessage 序列化为 {type:\"input\", data} 形态")
    void clientMessage_serializeInput() throws Exception {
        ClientMessage msg = new ClientMessage();
        msg.setType("input");
        msg.setData("ls\n");

        JsonNode node = mapper.readTree(mapper.writeValueAsString(msg));
        assertThat(node.get("type").asText()).isEqualTo("input");
        assertThat(node.get("data").asText()).isEqualTo("ls\n");
    }

    @Test
    @DisplayName("ClientMessage 反序列化 resize 消息")
    void clientMessage_parseResize() throws Exception {
        ClientMessage parsed = ClientMessage.parse("{\"type\":\"resize\",\"cols\":120,\"rows\":30}");
        assertThat(parsed.getType()).isEqualTo("resize");
        assertThat(parsed.getCols()).isEqualTo(120);
        assertThat(parsed.getRows()).isEqualTo(30);
    }

    @Test
    @DisplayName("WsMessages.status 序列化为 {type:\"status\", state, message}")
    void wsMessages_status() {
        JsonNode node = read(WsMessages.status("connected", "已连接"));
        assertThat(node.get("type").asText()).isEqualTo("status");
        assertThat(node.get("state").asText()).isEqualTo("connected");
        assertThat(node.get("message").asText()).isEqualTo("已连接");
    }

    @Test
    @DisplayName("WsMessages.output 序列化为 {type:\"output\", data}")
    void wsMessages_output() {
        JsonNode node = read(WsMessages.output("hello world"));
        assertThat(node.get("type").asText()).isEqualTo("output");
        assertThat(node.get("data").asText()).isEqualTo("hello world");
    }

    @Test
    @DisplayName("WsMessages.error 序列化为 {type:\"error\", message}")
    void wsMessages_error() {
        JsonNode node = read(WsMessages.error("boom"));
        assertThat(node.get("type").asText()).isEqualTo("error");
        assertThat(node.get("message").asText()).isEqualTo("boom");
    }

    private JsonNode read(String json) {
        try {
            return mapper.readTree(json);
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }
}
