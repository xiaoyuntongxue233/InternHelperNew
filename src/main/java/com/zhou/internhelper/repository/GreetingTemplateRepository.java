package com.zhou.internhelper.repository;

import com.zhou.internhelper.entity.GreetingTemplate;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface GreetingTemplateRepository extends JpaRepository<GreetingTemplate, Long> {

    Optional<GreetingTemplate> findByCode(String code);

    List<GreetingTemplate> findByEnabledTrueOrderByIdAsc();
}
