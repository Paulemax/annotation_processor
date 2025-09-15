package org.paul.annotation_processor.testmodel;

import org.paul.annotation_processor.PatchableField;
import org.paul.annotation_processor.JsonPatchOp;

public record DomainModelBarCopy(
    String bar,
    @PatchableField(operations = JsonPatchOp.ADD) Integer baz
) {}