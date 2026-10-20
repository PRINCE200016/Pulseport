package com.pulseport.enquiry;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface EnquiryNoteRepository extends JpaRepository<EnquiryNote, Long> {

    List<EnquiryNote> findByEnquiryIdOrderByCreatedAtAscIdAsc(Long enquiryId);
}
