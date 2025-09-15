package org.paul.annotation_processor;

public record DomainModelFoo(
    Integer id,
    String foo,
    @PatchableField(operations = {JsonPatchOp.ADD, JsonPatchOp.REPLACE}) String bar
) {
}
