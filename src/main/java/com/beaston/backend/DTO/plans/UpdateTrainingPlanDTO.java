package com.beaston.backend.DTO.plans;

import lombok.Getter;
import lombok.Setter;
import com.beaston.backend.DTO.ExerciseDTO;

import java.util.List;


@Getter
@Setter
public class UpdateTrainingPlanDTO {

    private Long lastModified;

    private String name;

    private List<Integer> daysOfWeek;

    private List<ExerciseDTO> exercises;
}
