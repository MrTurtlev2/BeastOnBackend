package com.beaston.backend.DTO.plans;

import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class ExerciseSetlDTO {
    private Long exerciseId;
    private String exerciseName;
    private int weight;
    private int repetitions;
}

