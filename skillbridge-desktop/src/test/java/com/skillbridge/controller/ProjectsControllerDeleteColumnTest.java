package com.skillbridge.controller;

import com.skillbridge.dao.ProjectDao;
import com.skillbridge.dao.SkillDao;
import com.skillbridge.dao.StudentDao;
import com.skillbridge.model.Project;
import com.skillbridge.model.ProjectSkillRequirement;
import com.skillbridge.model.Skill;
import com.skillbridge.model.Student;
import com.skillbridge.model.StudentSkill;
import com.skillbridge.desktop.AppContext;
import com.skillbridge.desktop.AppEventBus;
import com.skillbridge.service.MatchingService;
import com.skillbridge.service.ProjectService;
import com.skillbridge.service.StudentService;
import javafx.application.Platform;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableRow;
import javafx.scene.control.TableView;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ProjectsControllerDeleteColumnTest {

    @BeforeAll
    static void initJavaFxToolkit() throws InterruptedException {
        CountDownLatch latch = new CountDownLatch(1);
        try {
            Platform.startup(latch::countDown);
        } catch (IllegalStateException alreadyStarted) {
            latch.countDown();
        }
        Platform.setImplicitExit(false);
        assertTrue(latch.await(10, TimeUnit.SECONDS), "JavaFX toolkit failed to start");
    }

    @Test
    void deleteButtonAppearsOnAllOwnedRowsAndHidesOnNonOwnedRowsAcrossProjectSwitches() throws Throwable {
        Student aarav = new Student(1L, "Aarav Sharma", "aarav@skillbridge.edu", "CS", 3, 15, "Backend", "");
        Student priya = new Student(2L, "Priya Nair", "priya@skillbridge.edu", "CS", 4, 14, "UX", "");

        Skill mysql = new Skill(1L, "MySQL", "Database", "");
        Skill dsa = new Skill(2L, "Data Structures & Algorithms", "CS Core", "");
        Skill python = new Skill(3L, "Python", "AI / Data", "");
        Skill ux = new Skill(4L, "UI/UX Design", "Design", "");
        Skill git = new Skill(5L, "Git", "DevOps", "");
        Skill java = new Skill(6L, "Java", "Backend", "");
        Skill junit = new Skill(7L, "Unit Testing (JUnit)", "Quality", "");
        Skill rest = new Skill(8L, "REST APIs", "Backend", "");

        // Placed first (newest) and NOT owned by Aarav, with 4 requirements â€” reproduces exact initial cell reuse state
        Project nonOwned = new Project(3L, priya.getId(), "Peer Code Review Studio", "Desc", "DevTools",
                Project.ProjectStatus.OPEN, 3, 6);
        nonOwned.setOwnerName(priya.getFullName());
        nonOwned.setRequirements(new ArrayList<>(List.of(
                new ProjectSkillRequirement(3L, java, 4, 4.0, true),
                new ProjectSkillRequirement(3L, junit, 4, 3.5, true),
                new ProjectSkillRequirement(3L, git, 4, 3.0, false),
                new ProjectSkillRequirement(3L, rest, 3, 2.5, false)
        )));

        // Owned by Aarav, 6 requirements (4 reused indices + 2 expanded rows)
        Project ownedSix = new Project(2L, aarav.getId(), "Campus AI Study Planner", "Desc", "EdTech",
                Project.ProjectStatus.OPEN, 4, 10);
        ownedSix.setOwnerName(aarav.getFullName());
        ownedSix.setRequirements(new ArrayList<>(List.of(
                new ProjectSkillRequirement(2L, mysql, 4, 4.0, true),
                new ProjectSkillRequirement(2L, dsa, 4, 3.5, true),
                new ProjectSkillRequirement(2L, python, 3, 3.0, false),
                new ProjectSkillRequirement(2L, ux, 3, 2.5, false),
                new ProjectSkillRequirement(2L, git, 3, 2.0, false),
                new ProjectSkillRequirement(2L, java, 4, 2.0, false)
        )));

        // Second owned project with fewer rows (2 requirements)
        Project ownedTwo = new Project(1L, aarav.getId(), "Mini CLI Tool", "Desc", "Tools",
                Project.ProjectStatus.OPEN, 2, 4);
        ownedTwo.setOwnerName(aarav.getFullName());
        ownedTwo.setRequirements(new ArrayList<>(List.of(
                new ProjectSkillRequirement(1L, java, 4, 4.0, true),
                new ProjectSkillRequirement(1L, git, 3, 2.0, false)
        )));

        InMemoryProjectDao projectDao = new InMemoryProjectDao(List.of(nonOwned, ownedSix, ownedTwo));
        InMemorySkillDao skillDao = new InMemorySkillDao(List.of(mysql, dsa, python, ux, git, java, junit, rest));
        InMemoryStudentDao studentDao = new InMemoryStudentDao(List.of(aarav, priya));
        TestAppContext ctx = new TestAppContext(projectDao, skillDao, studentDao);
        ctx.getEventBus().setCurrentStudent(aarav);

        runOnFxThreadAndWait(() -> {
            ProjectsController controller = new ProjectsController(ctx);
            Parent root = controller.createView();
            Scene scene = new Scene(root, 1240, 820);
            refreshLayout(root);

            List<TableView<?>> tables = findTables(root);
            assertEquals(2, tables.size(), "Expected directory table and requirements table");
            @SuppressWarnings("unchecked")
            TableView<Project> projectsTable = (TableView<Project>) tables.get(0);
            @SuppressWarnings("unchecked")
            TableView<ProjectSkillRequirement> reqsTable = (TableView<ProjectSkillRequirement>) tables.get(1);

            // 1. Initial non-owned project (4 rows): 0 Delete buttons
            assertEquals(nonOwned.getId(), projectsTable.getSelectionModel().getSelectedItem().getId());
            assertEquals(4, reqsTable.getItems().size());
            assertEquals(0, findDeleteButtons(reqsTable).size(), "Non-owned project must not display Delete buttons");

            // 2. Switch to owned 6-row project: ALL 6 rows must display Delete buttons
            projectsTable.getSelectionModel().select(1);
            refreshLayout(root);
            assertEquals(ownedSix.getId(), projectsTable.getSelectionModel().getSelectedItem().getId());
            assertEquals(6, reqsTable.getItems().size());
            List<Button> ownedSixButtons = findDeleteButtons(reqsTable);
            assertEquals(6, ownedSixButtons.size(), "All 6 rows on owned project must display Delete buttons");

            // 3. Switch back to non-owned 4-row project: 0 Delete buttons (no stale buttons from cell reuse)
            projectsTable.getSelectionModel().select(0);
            refreshLayout(root);
            assertEquals(4, reqsTable.getItems().size());
            assertEquals(0, findDeleteButtons(reqsTable).size(), "Switching back to non-owned project must clear all Delete buttons");

            // 4. Switch to owned 6-row project and click Delete specifically on "MySQL" (row 0, previously reused)
            projectsTable.getSelectionModel().select(1);
            refreshLayout(root);
            Button mysqlDeleteBtn = findDeleteButtonForSkill(reqsTable, "MySQL");
            assertNotNull(mysqlDeleteBtn, "MySQL row must have a Delete button");
            mysqlDeleteBtn.fire();
            refreshLayout(root);

            // Verify only MySQL was removed and all 5 remaining rows still show Delete buttons
            assertEquals(5, reqsTable.getItems().size());
            assertFalse(reqsTable.getItems().stream().anyMatch(r -> "MySQL".equals(r.getSkill().getName())));
            assertTrue(reqsTable.getItems().stream().anyMatch(r -> "Git".equals(r.getSkill().getName())));
            assertTrue(reqsTable.getItems().stream().anyMatch(r -> "Java".equals(r.getSkill().getName())));
            assertEquals(5, findDeleteButtons(reqsTable).size(), "All 5 remaining rows must keep Delete buttons");

            // 5. Switch to smaller owned 2-row project: all 2 rows display Delete buttons
            projectsTable.getSelectionModel().select(2);
            refreshLayout(root);
            assertEquals(2, reqsTable.getItems().size());
            assertEquals(2, findDeleteButtons(reqsTable).size(), "All 2 rows on smaller owned project must display Delete buttons");
        });
    }

    private static void refreshLayout(Parent root) {
        root.applyCss();
        root.layout();
    }

    private static List<TableView<?>> findTables(Parent root) {
        List<TableView<?>> result = new ArrayList<>();
        for (Node n : root.lookupAll(".table-view")) {
            if (n instanceof TableView<?> tv) {
                result.add(tv);
            }
        }
        return result;
    }

    private static List<Button> findDeleteButtons(TableView<?> table) {
        List<Button> buttons = new ArrayList<>();
        for (Node n : table.lookupAll(".table-cell")) {
            if (n instanceof TableCell<?, ?> cell && !cell.isEmpty() && cell.getGraphic() instanceof Button btn) {
                if ("Delete".equals(btn.getText())) {
                    buttons.add(btn);
                }
            }
        }
        return buttons;
    }

    private static Button findDeleteButtonForSkill(TableView<ProjectSkillRequirement> table, String skillName) {
        for (Node n : table.lookupAll(".table-row-cell")) {
            if (n instanceof TableRow<?> row && !row.isEmpty()
                    && row.getItem() instanceof ProjectSkillRequirement req
                    && skillName.equals(req.getSkill().getName())) {
                for (Node cellNode : row.lookupAll(".table-cell")) {
                    if (cellNode instanceof TableCell<?, ?> cell && cell.getGraphic() instanceof Button btn
                            && "Delete".equals(btn.getText())) {
                        return btn;
                    }
                }
            }
        }
        return null;
    }

    private static void runOnFxThreadAndWait(Runnable action) throws Throwable {
        CountDownLatch latch = new CountDownLatch(1);
        AtomicReference<Throwable> error = new AtomicReference<>();
        Platform.runLater(() -> {
            try {
                action.run();
            } catch (Throwable t) {
                error.set(t);
            } finally {
                latch.countDown();
            }
        });
        assertTrue(latch.await(15, TimeUnit.SECONDS), "FX action timed out");
        if (error.get() != null) {
            throw error.get();
        }
    }

    private static class TestAppContext extends AppContext {
        private final ProjectService projectService;
        private final StudentService studentService;
        private final MatchingService matchingService = new MatchingService();
        private final AppEventBus eventBus = new AppEventBus();

        TestAppContext(ProjectDao projectDao, SkillDao skillDao, StudentDao studentDao) {
            this.projectService = new ProjectService(projectDao, skillDao);
            this.studentService = new StudentService(studentDao, skillDao);
        }

        @Override
        public ProjectService getProjectService() {
            return projectService;
        }

        @Override
        public StudentService getStudentService() {
            return studentService;
        }

        @Override
        public MatchingService getMatchingService() {
            return matchingService;
        }

        @Override
        public AppEventBus getEventBus() {
            return eventBus;
        }
    }

    private static class InMemoryProjectDao implements ProjectDao {
        private final Map<Long, Project> projects = new LinkedHashMap<>();

        InMemoryProjectDao(List<Project> initial) {
            for (Project p : initial) {
                projects.put(p.getId(), p);
            }
        }

        @Override
        public Project create(Project project) {
            projects.put(project.getId(), project);
            return project;
        }

        @Override
        public void update(Project project) {
            projects.put(project.getId(), project);
        }

        @Override
        public Optional<Project> findById(long id) {
            return Optional.ofNullable(projects.get(id)).map(this::copyProject);
        }

        @Override
        public List<Project> findAllWithDetails() {
            return projects.values().stream().map(this::copyProject).toList();
        }

        @Override
        public void upsertRequirement(ProjectSkillRequirement requirement) {
            Project p = projects.get(requirement.getProjectId());
            if (p != null) {
                p.getRequirements().removeIf(r -> r.getSkill().getId() == requirement.getSkill().getId());
                p.getRequirements().add(requirement);
            }
        }

        @Override
        public void removeRequirement(long projectId, long skillId) {
            Project p = projects.get(projectId);
            if (p != null) {
                p.getRequirements().removeIf(r -> r.getSkill().getId() == skillId);
            }
        }

        @Override
        public void addMember(long projectId, long studentId, String role) {
        }

        private Project copyProject(Project src) {
            Project copy = new Project(src.getId(), src.getOwnerId(), src.getTitle(), src.getDescription(),
                    src.getCategory(), src.getStatus(), src.getMaxTeamSize(), src.getDeadlineWeeks());
            copy.setOwnerName(src.getOwnerName());
            copy.setRequirements(new ArrayList<>(src.getRequirements()));
            copy.setMembers(new ArrayList<>(src.getMembers()));
            return copy;
        }
    }

    private static class InMemorySkillDao implements SkillDao {
        private final List<Skill> skills;

        InMemorySkillDao(List<Skill> skills) {
            this.skills = new ArrayList<>(skills);
        }

        @Override
        public List<Skill> findAll() {
            return List.copyOf(skills);
        }

        @Override
        public Optional<Skill> findByName(String name) {
            return skills.stream().filter(s -> s.getName().equalsIgnoreCase(name)).findFirst();
        }

        @Override
        public Skill createOrGet(String name, String category, String description) {
            return findByName(name).orElseGet(() -> {
                Skill s = new Skill(skills.size() + 1L, name, category, description);
                skills.add(s);
                return s;
            });
        }
    }

    private static class InMemoryStudentDao implements StudentDao {
        private final List<Student> students;

        InMemoryStudentDao(List<Student> students) {
            this.students = students;
        }

        @Override
        public Student create(Student student) {
            return student;
        }

        @Override
        public void updateProfile(Student student) {
        }

        @Override
        public Optional<Student> findById(long id) {
            return students.stream().filter(s -> s.getId() == id).findFirst();
        }

        @Override
        public Optional<Student> findByEmail(String email) {
            return students.stream().filter(s -> s.getEmail().equalsIgnoreCase(email)).findFirst();
        }

        @Override
        public List<Student> findAllWithSkills() {
            return students;
        }

        @Override
        public List<StudentSkill> findSkillsForStudent(long studentId) {
            return List.of();
        }

        @Override
        public void upsertStudentSkill(long studentId, long skillId, int proficiencyLevel, double yearsExperience) {
        }

        @Override
        public void removeStudentSkill(long studentId, long skillId) {
        }
    }
}
