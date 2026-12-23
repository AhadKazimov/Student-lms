package com.educationalproject.studentlms.controller;

import com.educationalproject.studentlms.service.AnnouncementService;
import com.educationalproject.studentlms.service.AnnouncementService.AnnouncementView;
import com.educationalproject.studentlms.service.AnnouncementService.EditAnnouncement;
import com.educationalproject.studentlms.service.AnnouncementService.NewAnnouncement;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** Announcements: teachers write them for a section, its students read them. The role comes from the path (SecurityConfig). */
@RestController
public class AnnouncementController {

    private final AnnouncementService announcements;

    public AnnouncementController(AnnouncementService announcements) {
        this.announcements = announcements;
    }

    @GetMapping("/api/teacher/sections/{id}/announcements")
    public List<AnnouncementView> ofSection(@PathVariable Integer id, Authentication auth) {
        return announcements.forTeacher(auth.getName(), id);
    }

    @PostMapping("/api/teacher/announcements")
    public AnnouncementView post(@RequestBody NewAnnouncement request, Authentication auth) {
        return announcements.post(auth.getName(), request);
    }

    @PutMapping("/api/teacher/announcements/{id}")
    public AnnouncementView edit(@PathVariable Integer id, @RequestBody EditAnnouncement request, Authentication auth) {
        return announcements.edit(auth.getName(), id, request);
    }

    @DeleteMapping("/api/teacher/announcements/{id}")
    public ResponseEntity<Void> delete(@PathVariable Integer id, Authentication auth) {
        announcements.delete(auth.getName(), id);
        return ResponseEntity.noContent().build();
    }

    /** The newest of the last two weeks, across the student's current courses. */
    @GetMapping("/api/student/announcements")
    public List<AnnouncementView> recent(Authentication auth) {
        return announcements.recentForStudent(auth.getName());
    }

    @GetMapping("/api/student/announcements/{courseSectionId}")
    public List<AnnouncementView> read(@PathVariable Integer courseSectionId, Authentication auth) {
        return announcements.forStudent(auth.getName(), courseSectionId);
    }
}
