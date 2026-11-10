package io.github.kevin.shellforge.ssh;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;

/**
 * WebSocket 服务端→客户端消息构造工具（JSON 序列化）。
 *
 * <p>协议：
 * <ul>
 *   <li>{@code {type:"status", state:"connecting|connected|disconnected|error", message:"..."}}</li>
 *   <li>{@code {type:"output", data:"...远端文本..."}}</li>
 *   <li>{@code {type:"error", message:"..."}}</li>
 * </ul>
 */
public final class WsMessages {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private WsMessages() {
    }

    public static String status(String state, String message) {
        return json("status", state, message, null);
    }

    public static String output(String data) {
        return json("output", null, null, data);
    }

    public static String error(String message) {
        return json("error", null, message, null);
    }

    private static String json(String type, String state, String message, String data) {
        try {
            ObjectNode node = MAPPER.createObjectNode();
            node.put("type", type);
            if (state != null) {
                node.put("state", state);
            }
            if (message != null) {
                node.put("message", message);
            }
            if (data != null) {
                node.put("data", data);
            }
            return MAPPER.writeValueAsString(node);
        } catch (Exception e) {
            // 序列化极少失败，降级为最简结构
            return "{\"type\":\"" + type + "\"}";
        }
    }
}
