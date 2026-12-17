package com.campusevents.service;

import com.campusevents.domain.Venue;
import com.campusevents.dto.VenueForm;
import com.campusevents.exception.BusinessException;
import com.campusevents.exception.NotFoundException;
import com.campusevents.repository.VenueRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.List;

@Service
public class VenueService {

    private final VenueRepository venueRepository;

    public VenueService(VenueRepository venueRepository) {
        this.venueRepository = venueRepository;
    }

    @Transactional(readOnly = true)
    public List<Venue> active() {
        return venueRepository.findAllByActiveTrueOrderByNameAsc();
    }

    @Transactional(readOnly = true)
    public List<Venue> all() {
        return venueRepository.findAllByOrderByNameAsc();
    }

    @Transactional(readOnly = true)
    public Venue get(Long id) {
        return venueRepository.findById(id).orElseThrow(() -> new NotFoundException("Venue not found"));
    }

    @Transactional
    public Venue create(VenueForm form) {
        String name = form.getName().trim();
        if (venueRepository.existsByNameIgnoreCase(name)) {
            throw new BusinessException("A venue named \"" + name + "\" already exists");
        }
        return venueRepository.save(new Venue(name, location(form), form.getCapacity()));
    }

    @Transactional
    public void update(Long id, VenueForm form) {
        Venue venue = get(id);
        String name = form.getName().trim();
        if (venueRepository.existsByNameIgnoreCaseAndIdNot(name, id)) {
            throw new BusinessException("A venue named \"" + name + "\" already exists");
        }
        venue.setName(name);
        venue.setLocation(location(form));
        venue.setCapacity(form.getCapacity());
    }

    @Transactional
    public void setActive(Long id, boolean active) {
        get(id).setActive(active);
    }

    private static String location(VenueForm form) {
        return StringUtils.hasText(form.getLocation()) ? form.getLocation().trim() : null;
    }
}
