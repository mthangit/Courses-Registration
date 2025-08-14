package com.database.courses_registry.repository;

import com.database.courses_registry.model.Registration;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;


public interface RegistrationRepository extends JpaRepository<Registration, Integer> {

    @Transactional
    @Modifying
    @Query(value = "INSERT INTO registration (student_id, courses_id, status) " +
            "VALUES (:studentId, :courseId, :status) " +
            "ON DUPLICATE KEY UPDATE status = :status", nativeQuery = true)
    int upsertRegistration(Integer studentId, Integer courseId, String status);
    
    @Query("SELECT r FROM Registration r WHERE r.student.id = :studentId AND r.course.id = :courseId")
    Optional<Registration> findByStudentIdAndCourseId(Integer studentId, Integer courseId);

    List<Registration> findByStudentId(Integer studentId);

}

