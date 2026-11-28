package com.recruitment.ai.dto.request;

import jakarta.validation.constraints.NotNull;
import java.util.UUID;

public record SaveJobRequest(@NotNull UUID jdId) {}
