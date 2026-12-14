package com.skillbridge.web;

import com.skillbridge.dao.InvitationDao;
import com.skillbridge.dao.JdbcInvitationDao;
import com.skillbridge.dao.JdbcProjectDao;
import com.skillbridge.dao.JdbcSkillDao;
import com.skillbridge.dao.JdbcStudentDao;
import com.skillbridge.dao.ProjectDao;
import com.skillbridge.dao.SkillDao;
import com.skillbridge.dao.StudentDao;
import com.skillbridge.database.ConnectionProvider;
import com.skillbridge.model.MatchResult;
import com.skillbridge.model.Project;
import com.skillbridge.model.ProjectSkillRequirement;
import com.skillbridge.model.Skill;
import com.skillbridge.model.Student;
import com.skillbridge.model.StudentSkill;
import com.skillbridge.service.AuthService;
import com.skillbridge.service.DashboardService;
import com.skillbridge.service.InvitationService;
import com.skillbridge.service.MatchingService;
import com.skillbridge.service.ProjectService;
import com.skillbridge.service.StudentService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import javax.sql.DataSource;
import java.lang.reflect.Field;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class CoreServiceWiringTest {

    @Autowired
    private ApplicationContext context;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ConnectionProvider connectionProvider;

    @Autowired
    private StudentDao studentDao;

    @Autowired
    private SkillDao skillDao;

    @Autowired
    private ProjectDao projectDao;

    @Autowired
    private InvitationDao invitationDao;

    @Autowired
    private AuthService authService;

    @Autowired
    private StudentService studentService;

    @Autowired
    private ProjectService projectService;

    @Autowired
    private MatchingService matchingService;

    @Autowired
    private InvitationService invitationService;

    @Autowired
    private DashboardService dashboardService;

    @Test
    void constructsAllCoreDaoAndServiceBeansUnderTestProfileWithoutMySql() {
        assertNotNull(connectionProvider);
        assertInstanceOf(JdbcStudentDao.class, studentDao);
        assertInstanceOf(JdbcSkillDao.class, skillDao);
        assertInstanceOf(JdbcProjectDao.class, projectDao);
        assertInstanceOf(JdbcInvitationDao.class, invitationDao);

        assertNotNull(authService);
        assertNotNull(studentService);
        assertNotNull(projectService);
        assertNotNull(matchingService);
        assertNotNull(invitationService);
        assertNotNull(dashboardService);

        assertTrue(context.getBeansOfType(DataSource.class).isEmpty(),
                "Test profile must not instantiate a live DataSource");
    }

    @Test
    void injectsConfiguredConnectionProviderIntoAllJdbcDaos() throws Exception {
        assertSame(connectionProvider, readField(studentDao, "connectionProvider"));
        assertSame(connectionProvider, readField(skillDao, "connectionProvider"));
        assertSame(connectionProvider, readField(projectDao, "connectionProvider"));
        assertSame(connectionProvider, readField(invitationDao, "connectionProvider"));
    }

    @Test
    void matchingServiceBeanEvaluatesInMemoryWithoutDatabase() {
        Skill javaSkill = new Skill(1L, "Java", "Backend", "Core Java");
        Student student = new Student();
        student.setId(10L);
        student.setFullName("Asha");
        student.setSkills(List.of(new StudentSkill(10L, javaSkill, 4, 2.0)));

        Project project = new Project();
        project.setId(20L);
        project.setTitle("SkillBridge Web");
        project.setRequirements(List.of(new ProjectSkillRequirement(20L, javaSkill, 4, 1.0, true)));

        MatchResult result = matchingService.evaluateStudentForProject(student, project);
        assertEquals(100.0, result.getWeightedScorePercent());
    }

    @Test
    void healthEndpointRemainsAvailableInTestProfile() throws Exception {
        mockMvc.perform(get("/api/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"))
                .andExpect(jsonPath("$.service").value("skillbridge-web"));
    }

    private static Object readField(Object target, String fieldName) throws Exception {
        Field field = target.getClass().getDeclaredField(fieldName);
        field.setAccessible(true);
        return field.get(target);
    }
}
