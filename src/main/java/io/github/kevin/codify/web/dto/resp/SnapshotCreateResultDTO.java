package io.github.kevin.codify.web.dto.resp;

import io.github.kevin.codify.web.dto.resp.SnapshotDTO;

import java.util.List;

/** Snapshot creation result returned to controllers. */
public record SnapshotCreateResultDTO(SnapshotDTO snapshot, List<String> trimmed) {
}
