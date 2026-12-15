package hu.budgetflix.api.model.dto.message;

import com.fasterxml.jackson.annotation.JsonProperty;

public record ProgressMessage(@JsonProperty("c") Integer c) {
}
