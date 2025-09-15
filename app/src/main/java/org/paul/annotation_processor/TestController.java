package org.paul.annotation_processor;

import java.util.List;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class TestController {

  @PatchMapping("/foo/{id}")
  public DomainModelFoo patchFoo(@PathVariable Integer id, List<String> fooList) {
    return null;
  }

}
