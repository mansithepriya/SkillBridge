package com.skillbridge;

import com.skillbridge.dao.InvitationDao;
import com.skillbridge.dao.JdbcInvitationDao;
import com.skillbridge.dao.JdbcProjectDao;
import com.skillbridge.dao.JdbcSkillDao;
import com.skillbridge.dao.JdbcStudentDao;
import com.skillbridge.database.ConnectionProvider;
import com.skillbridge.service.AuthService;
import com.skillbridge.service.DashboardService;
import com.skillbridge.service.InvitationService;
import com.skillbridge.service.MatchingService;
import com.skillbridge.service.ProjectService;
import com.skillbridge.service.StudentService;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CoreArchitectureBoundaryTest {

    @Test
    void skillbridgeCoreContainsNoJavaFxOrDesktopSessionState() throws IOException {
        Path coreMain = Paths.get("src", "main", "java");
        if (!Files.exists(coreMain)) {
            coreMain = Paths.get("skillbridge-core", "src", "main", "java");
        }
        assertTrue(Files.exists(coreMain), "Expected skillbridge-core main source tree");

        List<Path> javaFiles;
        try (Stream<Path> walk = Files.walk(coreMain)) {
            javaFiles = walk.filter(p -> p.toString().endsWith(".java")).toList();
        }
        assertFalse(javaFiles.isEmpty());

        for (Path file : javaFiles) {
            String source = Files.readString(file);
            assertFalse(source.contains("import javafx."),
                    "Core file must not import JavaFX: " + file);
            assertFalse(source.contains("AppContext") || source.contains("AppEventBus"),
                    "Core file must not reference desktop AppContext/AppEventBus: " + file);
        }

        // Verify AppContext & AppEventBus are no longer on core classpath
        assertThrows(ClassNotFoundException.class, () -> Class.forName("com.skillbridge.service.AppContext"));
        assertThrows(ClassNotFoundException.class, () -> Class.forName("com.skillbridge.service.AppEventBus"));
    }

    @Test
    void coreServicesCanBeConstructedIndependentlyWithExplicitProvider() {
        ConnectionProvider dummyProvider = () -> {
            throw new UnsupportedOperationException("No DB connection expected on construction");
        };
        JdbcSkillDao skillDao = new JdbcSkillDao(dummyProvider);
        JdbcStudentDao studentDao = new JdbcStudentDao(dummyProvider);
        JdbcProjectDao projectDao = new JdbcProjectDao(dummyProvider, studentDao);
        InvitationDao invitationDao = new JdbcInvitationDao(dummyProvider);

        AuthService auth = new AuthService(studentDao);
        StudentService students = new StudentService(studentDao, skillDao);
        ProjectService projects = new ProjectService(projectDao, skillDao);
        MatchingService matching = new MatchingService();
        InvitationService invitations = new InvitationService(invitationDao);
        DashboardService dashboard = new DashboardService(students, projects, matching, invitations);

        assertNotNull(auth);
        assertNotNull(dashboard);
    }
}
