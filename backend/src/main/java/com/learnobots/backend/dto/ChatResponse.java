
package com.learnobots.backend.dto;

import java.util.List;

public record ChatResponse(
    Long sessionId,
    String answer,
    boolean grounded,
    List<SourceReference> sources
) {}
