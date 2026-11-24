package com.beaston.backend.services;

import com.beaston.backend.DTO.*;
import com.beaston.backend.DTO.plans.AssignPlanToDayDTO;
import com.beaston.backend.DTO.plans.UpdateTrainingPlanDTO;
import com.beaston.backend.entities.*;
import com.beaston.backend.repositories.CustomerRepository;
import com.beaston.backend.repositories.TrainingPlanRepository;
import com.beaston.backend.repositories.TrainingScheduleRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

@Service
public class TrainingPlanService {

    @Autowired
    private TrainingPlanRepository trainingPlanRepository;

    @Autowired
    private CustomerRepository customerRepository;

    @Autowired
    private TrainingScheduleRepository trainingScheduleRepository;

    @Autowired
    private CustomerService customerService;

    @Transactional
    public TrainingPlan createPlan(TrainingPlanDTO dto) {
        Long customerId = customerService.getAuthenticatedCustomerId();
        Customer customer = customerRepository.findById(customerId)
                .orElseThrow(() -> new RuntimeException("Customer not found"));

        TrainingPlan plan = new TrainingPlan();
        plan.setCustomer(customer);
        plan.setName(dto.getName());
        plan.setUuid(dto.getUuid());
        plan.setLastModified(dto.getLastModified());

        if (dto.getDaysOfWeek() != null) {
            for (Integer day : dto.getDaysOfWeek()) {
                TrainingSchedule schedule = new TrainingSchedule();
                schedule.setTrainingPlan(plan);
                schedule.setDayOfWeek(day);
                plan.getTrainingSchedules().add(schedule);
            }
        }

        if (dto.getExercises() != null) {
            int orderIndex = 1;
            for (ExerciseDTO exDto : dto.getExercises()) {
                TrainingPlanExercise tpe = new TrainingPlanExercise();
                tpe.setTrainingPlan(plan);
                tpe.setExerciseName(exDto.getName());
                tpe.setOrderIndex(orderIndex++);

                if (exDto.getSets() != null) {
                    int setIndex = 1;
                    for (ExerciseSetDTO setDto : exDto.getSets()) {
                        ExerciseSet set = new ExerciseSet();
                        set.setTrainingPlanExercise(tpe);
                        set.setWeight(setDto.getWeight());
                        set.setRepetitions(setDto.getRepetitions());
                        set.setSetNumber(setIndex++);
                        tpe.getSets().add(set);
                    }
                }

                plan.getTrainingPlanExercises().add(tpe);
            }
        }

        return trainingPlanRepository.save(plan);
    }

    public List<WeeklyPlanResponseDTO> getWeeklySchedule(Long customerId) {
        List<TrainingPlan> plans = trainingPlanRepository.findByCustomerId(customerId);

        return plans.stream()
                .map(plan -> {
                    List<Integer> daysOfWeekForScheduleResponse =
                            plan.getTrainingSchedules()
                                    .stream()
                                    .map(item -> item.getDayOfWeek())
                                    .toList();

                    WeeklyPlanResponseDTO dto = new WeeklyPlanResponseDTO();
                    dto.setUuid(plan.getUuid());
                    dto.setName(plan.getName());
                    dto.setDaysOfWeek(daysOfWeekForScheduleResponse);

                    List<ExerciseDetailDTO> exerciseDetails = plan.getTrainingPlanExercises().stream().map(tpe -> {
                        ExerciseDetailDTO exDto = new ExerciseDetailDTO();
                        exDto.setName(tpe.getExerciseName());
                        exDto.setSets(tpe.getSets().stream().map(set -> {
                            ExerciseSetDTO setDto = new ExerciseSetDTO();
                            setDto.setWeight(set.getWeight());
                            setDto.setRepetitions(set.getRepetitions());
                            return setDto;
                        }).collect(Collectors.toList()));
                        return exDto;
                    }).collect(Collectors.toList());

                    dto.setExercises(exerciseDetails);
                    return dto;
                })
                .collect(Collectors.toList());
    }

    public void removePlan(Long customerId, String uuid) {
        List<TrainingPlan> plans = trainingPlanRepository.findByCustomerId(customerId);
        TrainingPlan userPlan = plans.stream().filter(plan -> uuid.equals(plan.getUuid())).findFirst().orElseThrow(() -> new RuntimeException("Plan not found"));
        if (userPlan != null) {
            trainingPlanRepository.delete(userPlan);
            return;
        }
        new ResponseEntity<>("Plan not found", null, HttpStatus.NOT_FOUND);
    }

    public void assignPlanToDay(Long customerId, AssignPlanToDayDTO dto) {
        List<TrainingPlan> userPlans =
                trainingPlanRepository.findByCustomerId(customerId);

        TrainingPlan userPlan = userPlans.stream()
                .filter(plan -> dto.getUuid().equals(plan.getUuid()))
                .findFirst()
                .orElseThrow(() -> new RuntimeException("Plan not found"));

        List<TrainingSchedule> foundSchedules = trainingScheduleRepository.findByTrainingPlan(userPlan);

        boolean alreadyAssigned = foundSchedules.stream()
                .anyMatch(schedule -> schedule.getDayOfWeek().equals(dto.getDay()));

        if (alreadyAssigned) {
            throw new RuntimeException("Schedule already assigned");
        }

        TrainingSchedule schedule = new TrainingSchedule();
        schedule.setDayOfWeek(dto.getDay());
        schedule.setTrainingPlan(userPlan);

        trainingScheduleRepository.save(schedule);
    }


    @Transactional
    public void unassignPlanForDay(Long customerId, AssignPlanToDayDTO dto) {
        List<TrainingPlan> userPlans =
                trainingPlanRepository.findByCustomerId(customerId);


        TrainingPlan userPlan = userPlans.stream()
                .filter(plan -> dto.getUuid().equals(plan.getUuid()))
                .findFirst()
                .orElseThrow(() -> new RuntimeException("Plan not found"));

        List<TrainingSchedule> foundSchedules = trainingScheduleRepository.findByTrainingPlan(userPlan);


        Optional<TrainingSchedule> foundSchedule = foundSchedules.stream()
                .filter(schedule -> schedule.getDayOfWeek().equals(dto.getDay()))
                .findFirst();

        if (foundSchedule.isPresent()) {
            trainingScheduleRepository.delete(foundSchedule.get());
        }
    }


    @Transactional
    public void updatePlan(Long customerId, String uuid, UpdateTrainingPlanDTO dto) {
        List<TrainingPlan> userPlans = trainingPlanRepository.findByCustomerId(customerId);

        List<TrainingPlan> plansWithConflictedDaysOfWeek = userPlans.stream().filter(plan -> !plan.getUuid().equals(uuid) && plan.getTrainingSchedules().stream().anyMatch(schedule ->
                dto.getDaysOfWeek().contains(schedule.getDayOfWeek()))).toList();

        List<TrainingSchedule> schedulesWithConflictedDays = new ArrayList<>();

        plansWithConflictedDaysOfWeek.forEach(plan -> plan.getTrainingSchedules().stream().filter(schedule ->
                dto.getDaysOfWeek().contains(schedule.getDayOfWeek())).forEach(matchingSchedule -> schedulesWithConflictedDays.add(matchingSchedule)));

        //Mental note: JPA obserwuje obiekty planów, dzięki orphanRemoval=true i usunięcie shedule z kolekcji z listy
        // schedulesWithConflictedDays obserowowany obiekt przez JPA triggeruje zapytanie SQL
        schedulesWithConflictedDays.forEach(schedule -> schedule.getTrainingPlan().getTrainingSchedules().remove(schedule));

        TrainingPlan userPlan = userPlans.stream().filter(plan -> uuid.equals(plan.getUuid())).findFirst().orElseThrow(() -> new RuntimeException("Plan not found"));
        userPlan.setName(dto.getName());
        userPlan.setLastModified(dto.getLastModified());
        userPlan.getTrainingSchedules().clear();
        userPlan.getTrainingPlanExercises().clear();

        for (ExerciseDTO exerciseDto : dto.getExercises()) {
            TrainingPlanExercise exercise = new TrainingPlanExercise();
            exercise.setExerciseName(exerciseDto.getName());
            exercise.setTrainingPlan(userPlan);
            exercise.setOrderIndex(exerciseDto.getOrderIndex());

            if (exerciseDto.getSets() != null) {
                for (ExerciseSetDTO exerciseSet : exerciseDto.getSets()) {
                    ExerciseSet newSet = new ExerciseSet();
                    newSet.setRepetitions(exerciseSet.getRepetitions());
                    newSet.setSetNumber(exerciseSet.getSetNumber());
                    newSet.setWeight(exerciseSet.getWeight());

                    newSet.setTrainingPlanExercise(exercise);
                    exercise.getSets().add(newSet);
                }
            }

            userPlan.getTrainingPlanExercises().add(exercise);
        }

        for (Integer day : dto.getDaysOfWeek()) {
            TrainingSchedule schedule = new TrainingSchedule();
            schedule.setDayOfWeek(day);
            schedule.setTrainingPlan(userPlan);

            userPlan.getTrainingSchedules().add(schedule);
        }

        trainingPlanRepository.save(userPlan);
    }

//    @Transactional
//    public TrainingPlan addExerciseToPlan(Long planId, ExerciseDTO dto) {
//        TrainingPlan plan = trainingPlanRepository.findById(planId)
//                .orElseThrow(() -> new RuntimeException("Plan not found"));
//
//        TrainingPlanExercise tpe = new TrainingPlanExercise();
//        tpe.setTrainingPlan(plan);
//        tpe.setExerciseName(dto.getName());
//
//        if (dto.getOrderIndex() != null) {
//            tpe.setOrderIndex(dto.getOrderIndex());
//        } else {
//            int nextOrder = plan.getTrainingPlanExercises().size() + 1;
//            tpe.setOrderIndex(nextOrder);
//        }
//
//        if (dto.getSets() == null || dto.getSets().isEmpty()) {
//            ExerciseSet defaultSet = new ExerciseSet();
//            defaultSet.setTrainingPlanExercise(tpe);
//            defaultSet.setWeight(1.0);
//            defaultSet.setRepetitions(1);
//            defaultSet.setSetNumber(1);
//            tpe.getSets().add(defaultSet);
//        } else {
//            int setNumber = 1;
//            for (ExerciseSetDTO setDto : dto.getSets()) {
//                ExerciseSet set = new ExerciseSet();
//                set.setTrainingPlanExercise(tpe);
//                set.setWeight(setDto.getWeight());
//                set.setRepetitions(setDto.getRepetitions());
//                set.setSetNumber(setNumber++);
//                tpe.getSets().add(set);
//            }
//        }
//
//        plan.getTrainingPlanExercises().add(tpe);
//        return trainingPlanRepository.save(plan);
//    }
}
