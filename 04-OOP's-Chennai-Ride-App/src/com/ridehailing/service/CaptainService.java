package com.ridehailing.service;

import com.ridehailing.model.user.Captain;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public class CaptainService {

    private final List<Captain> captains = new ArrayList<>();

    public Captain register(Captain captain) {
        if (captain == null) {
            throw new IllegalArgumentException("Captain cannot be null");
        }
        captains.add(captain);
        return captain;
    }

    public List<Captain> allCaptains() {
        return Collections.unmodifiableList(captains);
    }
}
