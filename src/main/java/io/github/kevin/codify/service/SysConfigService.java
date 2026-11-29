package io.github.kevin.codify.service;

import io.github.kevin.codify.web.dto.resp.SysConfigDTO;
import java.util.List;
import java.util.Map;

/** Platform configuration boundary used by administration and internal services. */
public interface SysConfigService {

    String SHARE_EXPIRY_HOURS = "share.default-expiry-hours";
    String SHARE_DEFAULT_SCOPE = "share.default-scope";
    String PREVIEW_CDN_ALLOWLIST = "preview.cdn-allowlist";
    String WORKSPACE_QUOTA_BYTES = "workspace.quota-bytes";
    String SNAPSHOT_RETAIN_COUNT = "snapshot.auto-retain-count";
    String ENGINEERING_ENABLED = "engineering.enabled";

    List<SysConfigDTO> list();

    /** Reads a value without changing the caller's authorization context. */
    String get(String key, String defaultValue);

    void put(String key, String value);
}
