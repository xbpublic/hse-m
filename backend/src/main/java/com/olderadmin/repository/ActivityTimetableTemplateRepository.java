package com.olderadmin.repository;

import com.olderadmin.model.ActivityTimetableTemplate;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import java.util.Optional;

public interface ActivityTimetableTemplateRepository extends JpaRepository<ActivityTimetableTemplate, Long>, JpaSpecificationExecutor<ActivityTimetableTemplate> {

    Optional<ActivityTimetableTemplate> findByTemplateCode(String templateCode);
}
