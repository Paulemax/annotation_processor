package org.paul.annotation_processor.testmodel;

import org.paul.annotation_processor.PatchableField;
import org.paul.annotation_processor.JsonPatchOp;

public record DomainModelFooCopy(
    Integer id,
    String foo,
    @PatchableField(operations = {JsonPatchOp.ADD, JsonPatchOp.REPLACE}) DomainModelBarCopy bar
) {}