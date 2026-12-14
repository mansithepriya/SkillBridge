package com.skillbridge.web.config;

import com.skillbridge.dao.InvitationDao;
import com.skillbridge.dao.JdbcInvitationDao;
import com.skillbridge.dao.JdbcProjectDao;
import com.skillbridge.dao.JdbcSkillDao;
import com.skillbridge.dao.JdbcStudentDao;
import com.skillbridge.dao.ProjectDao;
import com.skillbridge.dao.SkillDao;
import com.skillbridge.dao.StudentDao;
import com.skillbridge.database.ConnectionProvider;
import com.skillbridge.service.AuthService;
import com.skillbridge.service.DashboardService;
import com.skillbridge.service.InvitationService;
import com.skillbridge.service.MatchingService;
import com.skillbridge.service.ProjectService;
import com.skillbridge.service.StudentService;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Exposes existing {@code skillbridge-core} JDBC DAOs and business services
 * as Spring-managed beans without duplicating core business logic.
 */
@Configuration
public class CoreServiceConfiguration {

    @Bean
    public StudentDao studentDao(ConnectionProvider connectionProvider) {
        return new JdbcStudentDao(connectionProvider);
    }

    @Bean
    public SkillDao skillDao(ConnectionProvider connectionProvider) {
        return new JdbcSkillDao(connectionProvider);
    }

    @Bean
    public ProjectDao projectDao(ConnectionProvider connectionProvider, StudentDao studentDao) {
        return new JdbcProjectDao(connectionProvider, studentDao);
    }

    @Bean
    public InvitationDao invitationDao(ConnectionProvider connectionProvider) {
        return new JdbcInvitationDao(connectionProvider);
    }

    @Bean
    public AuthService authService(StudentDao studentDao) {
        return new AuthService(studentDao);
    }

    @Bean
    public StudentService studentService(StudentDao studentDao, SkillDao skillDao) {
        return new StudentService(studentDao, skillDao);
    }

    @Bean
    public ProjectService projectService(ProjectDao projectDao, SkillDao skillDao) {
        return new ProjectService(projectDao, skillDao);
    }

    @Bean
    public MatchingService matchingService() {
        return new MatchingService();
    }

    @Bean
    public InvitationService invitationService(InvitationDao invitationDao) {
        return new InvitationService(invitationDao);
    }

    @Bean
    public DashboardService dashboardService(StudentService studentService,
                                             ProjectService projectService,
                                             MatchingService matchingService,
                                             InvitationService invitationService) {
        return new DashboardService(studentService, projectService, matchingService, invitationService);
    }
}
