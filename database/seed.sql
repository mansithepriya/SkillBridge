-- SkillBridge Sample Seed Data
-- Note: Demo account password for all seeded users is "SkillBridge@2026"
-- PBKDF2WithHmacSHA256 hashes are generated dynamically or use fixed deterministic demo hashes below.

USE skillbridge;

INSERT IGNORE INTO skills (id, name, category, description) VALUES
(1, 'Java', 'Backend', 'Core Java 21, OOP, Streams, Concurrency'),
(2, 'JavaFX', 'Frontend', 'Desktop UI with FXML, CSS, and event bindings'),
(3, 'MySQL', 'Database', 'Relational schema design, SQL queries, indexing'),
(4, 'Python', 'AI / Data', 'Scripting, data pipelines, and ML prototyping'),
(5, 'Machine Learning', 'AI / Data', 'Supervised learning, feature engineering, evaluation'),
(6, 'React', 'Frontend', 'Component architecture, hooks, state management'),
(7, 'REST APIs', 'Backend', 'HTTP resource modeling, JSON serialization, auth'),
(8, 'Docker', 'DevOps', 'Containerization and multi-service local stacks'),
(9, 'UI/UX Design', 'Design', 'Wireframing, usability heuristics, prototyping'),
(10, 'Git', 'DevOps', 'Branching workflows, code review, conflict resolution'),
(11, 'Data Structures & Algorithms', 'CS Core', 'Graphs, greedy algorithms, complexity analysis'),
(12, 'Unit Testing (JUnit)', 'Quality', 'Automated test suites, mocking, assertions');
