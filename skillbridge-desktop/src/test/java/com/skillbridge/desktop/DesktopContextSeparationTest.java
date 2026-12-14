package com.skillbridge.desktop;

import com.skillbridge.model.Student;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

class DesktopContextSeparationTest {

    @Test
    void desktopAppContextAndEventBusRemainFunctionalForDesktopClient() {
        AppContext ctx = new AppContext();
        assertNotNull(ctx.getConnectionManager());
        assertNotNull(ctx.getSchemaInitializer());
        assertNotNull(ctx.getAuthService());
        assertNotNull(ctx.getStudentService());
        assertNotNull(ctx.getProjectService());
        assertNotNull(ctx.getMatchingService());
        assertNotNull(ctx.getInvitationService());
        assertNotNull(ctx.getDashboardService());
        assertNotNull(ctx.getEventBus());

        int[] eventsSeen = {0};
        ctx.getEventBus().subscribe(e -> eventsSeen[0]++);
        Student s = new Student(1L, "Aarav", "aarav@edu", "CS", 3, 15, "Backend", "");
        ctx.getEventBus().setCurrentStudent(s);

        assertEquals(s, ctx.getEventBus().getCurrentStudent());
        assertEquals(1, eventsSeen[0]);
    }
}
