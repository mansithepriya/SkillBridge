package com.skillbridge.desktop;

import com.skillbridge.dao.InvitationDao;
import com.skillbridge.dao.JdbcInvitationDao;
import com.skillbridge.dao.JdbcProjectDao;
import com.skillbridge.dao.JdbcSkillDao;
import com.skillbridge.dao.JdbcStudentDao;
import com.skillbridge.dao.ProjectDao;
import com.skillbridge.dao.SkillDao;
import com.skillbridge.dao.StudentDao;
import com.skillbridge.database.DatabaseConnectionManager;
import com.skillbridge.database.SchemaInitializer;
import com.skillbridge.service.AuthService;
import com.skillbridge.service.DashboardService;
import com.skillbridge.service.InvitationService;
import com.skillbridge.service.MatchingService;
import com.skillbridge.service.ProjectService;
import com.skillbridge.service.StudentService;

/**
 * Desktop-only dependency registry and session event bus holder for the JavaFX client.
 */
public class AppContext {

    private final DatabaseConnectionManager connectionManager;
    private final SchemaInitializer schemaInitializer;
    private final SkillDao skillDao;
    private final StudentDao studentDao;
    private final ProjectDao projectDao;
    private final InvitationDao invitationDao;
    private final AuthService authService;
    private final StudentService studentService;
    private final ProjectService projectService;
    private final MatchingService matchingService;
    private final InvitationService invitationService;
    private final DashboardService dashboardService;
    private final AppEventBus eventBus;

    public AppContext() {
        this.connectionManager = new DatabaseConnectionManager();
        this.schemaInitializer = new SchemaInitializer(this.connectionManager);
        this.skillDao = new JdbcSkillDao(this.connectionManager);
        this.studentDao = new JdbcStudentDao(this.connectionManager);
        this.projectDao = new JdbcProjectDao(this.connectionManager, this.studentDao);
        this.invitationDao = new JdbcInvitationDao(this.connectionManager);
        this.authService = new AuthService(this.studentDao);
        this.studentService = new StudentService(this.studentDao, this.skillDao);
        this.projectService = new ProjectService(this.projectDao, this.skillDao);
        this.matchingService = new MatchingService();
        this.invitationService = new InvitationService(this.invitationDao);
        this.dashboardService = new DashboardService(
                this.studentService, this.projectService, this.matchingService, this.invitationService);
        this.eventBus = new AppEventBus();
    }

    public DatabaseConnectionManager getConnectionManager() {
        return connectionManager;
    }

    public SchemaInitializer getSchemaInitializer() {
        return schemaInitializer;
    }

    public AuthService getAuthService() {
        return authService;
    }

    public StudentService getStudentService() {
        return studentService;
    }

    public ProjectService getProjectService() {
        return projectService;
    }

    public MatchingService getMatchingService() {
        return matchingService;
    }

    public InvitationService getInvitationService() {
        return invitationService;
    }

    public DashboardService getDashboardService() {
        return dashboardService;
    }

    public AppEventBus getEventBus() {
        return eventBus;
    }
}
