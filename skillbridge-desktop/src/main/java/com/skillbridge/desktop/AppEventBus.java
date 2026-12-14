package com.skillbridge.desktop;

import com.skillbridge.model.Student;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * Desktop-only reactive session holder and UI event bus so JavaFX views refresh
 * when student skills, projects, or invitations change.
 */
public class AppEventBus {

    public enum EventType {
        SESSION_CHANGED,
        PROFILE_UPDATED,
        PROJECTS_UPDATED,
        INVITATIONS_UPDATED,
        DB_STATUS_CHANGED
    }

    private Student currentStudent;
    private final List<Consumer<EventType>> listeners = new ArrayList<>();

    public Student getCurrentStudent() {
        return currentStudent;
    }

    public void setCurrentStudent(Student currentStudent) {
        this.currentStudent = currentStudent;
        publish(EventType.SESSION_CHANGED);
    }

    public void subscribe(Consumer<EventType> listener) {
        listeners.add(listener);
    }

    public void publish(EventType eventType) {
        for (Consumer<EventType> listener : List.copyOf(listeners)) {
            listener.accept(eventType);
        }
    }
}
