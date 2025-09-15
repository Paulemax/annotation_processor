package org.paul.annotation_processor;

public record JsonPatchDto(JsonPatchOp op, String path, Object value) {
}
