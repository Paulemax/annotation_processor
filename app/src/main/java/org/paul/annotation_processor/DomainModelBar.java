package org.paul.annotation_processor;

public record DomainModelBar(String bar, @PatchableField(operations=JsonPatchOp.ADD) Integer baz) {
}
