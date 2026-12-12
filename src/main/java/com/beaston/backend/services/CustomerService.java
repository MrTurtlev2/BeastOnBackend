package com.beaston.backend.services;

import com.beaston.backend.entities.Customer;
import com.beaston.backend.entities.TrainingPlan;
import com.beaston.backend.repositories.CustomerRepository;
import com.beaston.backend.repositories.TrainingPlanRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

@Service
public class CustomerService implements UserDetailsService {

    @Autowired
    private CustomerRepository customerRepository;
    @Autowired
    private TrainingPlanRepository trainingPlanRepository;

    @Override
    public UserDetails loadUserByUsername(String email) throws UsernameNotFoundException {
        Customer customer = customerRepository.findByEmail(email);

        if (customer == null) {
            throw new UsernameNotFoundException("Użytkownik nie istnieje: " + email);
        }
        var springUser = User.withUsername(customer.getEmail())
                .password(customer.getPasswordHash())
                .roles(customer.getRole())
                .build();

        return springUser;
    }

    public Long getAuthenticatedCustomerId() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();

        if (authentication.getPrincipal() instanceof Jwt jwt) {
            return jwt.getClaim("id");
        }
        throw new IllegalStateException("Brak uwierzytelnienia");
    }

    @Transactional
    public void removeUserAccount(Long customerId) {
        Optional<Customer> customer = customerRepository.findById(customerId);
        if (customer.isEmpty()) return;
 
        List<TrainingPlan> userPlans = trainingPlanRepository.findByCustomerId(customerId);

        for (TrainingPlan userPlan : userPlans) {
            trainingPlanRepository.delete(userPlan);
        }

        customerRepository.delete(customer.get());
    }
}
