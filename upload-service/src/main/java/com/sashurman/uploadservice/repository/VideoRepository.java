package com.sashurman.uploadservice.repository;

import com.sashurman.uploadservice.entity.Video;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface VideoRepository extends JpaRepository<Video, UUID> {
}
