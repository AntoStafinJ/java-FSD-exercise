package com.ridehailing.notification;

import com.ridehailing.model.user.User;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class NotificationLog {

    private final Map<String, List<String>> logsByUserId = new LinkedHashMap<>();

    public void record(User recipient, String channel, RideEvent event, String message) {
        String entry = "[" + channel + "][" + event + "] " + message;
        logsByUserId.computeIfAbsent(recipient.getId(), k -> new ArrayList<>()).add(entry);
    }

    public List<String> getMessagesFor(User user) {
        return Collections.unmodifiableList(logsByUserId.getOrDefault(user.getId(), List.of()));
    }

    public void printFor(User user) {
        System.out.println("Notifications for " + user.getName() + " (" + user.getId() + "):");
        for (String msg : getMessagesFor(user)) {
            System.out.println("  " + msg);
        }
    }
}
