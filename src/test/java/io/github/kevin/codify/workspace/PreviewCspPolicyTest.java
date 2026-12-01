package io.github.kevin.codify.workspace;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.kevin.codify.common.BusinessException;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class PreviewCspPolicyTest {

    private final ObjectMapper mapper = new ObjectMapper();

    @Test
    void usesDefaultOriginsForBlankAllowlist() throws Exception {
        assertThat(PreviewCspPolicy.origins(null)).containsExactly(
                "https://cdn.jsdelivr.net", "https://unpkg.com", "https://cdnjs.cloudflare.com");
        assertThat(mapper.readTree(PreviewCspPolicy.normalize(" "))).isEqualTo(
                mapper.readTree("[\"https://cdn.jsdelivr.net\",\"https://unpkg.com\","
                        + "\"https://cdnjs.cloudflare.com\"]"));
    }

    @Test
    void preservesCustomOriginsAndScriptUrlsWhenNormalizing() throws Exception {
        String normalized = PreviewCspPolicy.normalize(
                "[\"https://mirror.example.com\",\"https://mirror.example.com/lib/vue@3.js\"]");
        assertThat(mapper.readTree(normalized)).isEqualTo(mapper.readTree(
                "[\"https://mirror.example.com\",\"https://mirror.example.com/lib/vue@3.js\"]"));
        assertThat(PreviewCspPolicy.origins(normalized))
                .containsExactly("https://mirror.example.com");
        assertThat(PreviewCspPolicy.customScriptUrls(normalized))
                .containsExactly("https://mirror.example.com/lib/vue@3.js");
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "not-json", "{}", "[\"http://mirror.example.com\"]",
        "[\"https://user:pass@mirror.example.com\"]",
        "[\"https://mirror.example.com/lib.js?v=1\"]",
        "[\"https://mirror.example.com/lib.js#fragment\"]",
        "[\"https:///missing-host\"]", "[1]",
        "[\"https://a.example\",\"https://b.example\",\"https://c.example\",\"https://d.example\","
            + "\"https://e.example\",\"https://f.example\",\"https://g.example\",\"https://h.example\","
            + "\"https://i.example\",\"https://j.example\",\"https://k.example\"]"
    })
    void rejectsUnsafeAllowlists(String allowlist) {
        assertThatThrownBy(() -> PreviewCspPolicy.normalize(allowlist))
                .isInstanceOf(BusinessException.class);
    }

    @Test
    void filtersDefaultUrlsAndFailsClosedForInvalidLegacyConfiguration() {
        String allowlist = "[\"https://mirror.example.com\"]";
        assertThat(PreviewCspPolicy.filterUrls(List.of(
                "https://cdn.jsdelivr.net/npm/vue@3.js", "https://mirror.example.com/vue.js"), allowlist))
                .containsExactly("https://mirror.example.com/vue.js");
        String csp = PreviewCspPolicy.contentSecurityPolicy("broken");
        assertThat(csp).contains("object-src 'none'").doesNotContain("https://");
    }

    @Test
    void sandboxedPagesCannotCallMainSiteApis() {
        String csp = PreviewCspPolicy.contentSecurityPolicy(null);
        assertThat(csp).contains("connect-src 'none'", "base-uri 'none'", "form-action 'none'",
                "sandbox allow-scripts allow-forms allow-modals allow-downloads")
                .doesNotContain("allow-same-origin", "connect-src 'self'");
    }

    @Test
    void courseLoaderUsesOnlyAllowedAndCustomScripts() {
        String allowlist = "[\"https://mirror.example.com/lib/vue.global.prod.js\"]";
        String loader = CourseTemplates.cdnLoader("VUE", allowlist);
        assertThat(loader).contains("https://mirror.example.com/lib/vue.global.prod.js")
                .doesNotContain("cdn.jsdelivr.net", "unpkg.com", "cdnjs.cloudflare.com");
        assertThat(loader).contains("/__codify/vendor/vue.js");
    }
}
