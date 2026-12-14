# SkillBridge – Manual Screenshot Capture Checklist

Because automated headless browser verification against `https://skillbridge-frontend-staging.up.railway.app` was blocked by URL permission rules during the final audit, capture these **10 figures** manually in your browser and Railway dashboard, then insert them into the corresponding `[Screenshot Placeholder – Figure N]` slots in `SkillBridge_Project_Report.docx` / final submission.

> **Privacy & Security Reminder:** Before taking screenshots, never display your Railway environment variables panel in cleartext (blur/crop out any secret values if capturing Railway settings), and avoid capturing browser DevTools cookies containing `SKILLBRIDGE_SESSION` or `XSRF-TOKEN`.

---

## Pre-Capture Setup (Recommended Test Flow)
1. Open an Incognito/Private browser window at **`https://skillbridge-frontend-staging.up.railway.app`**.
2. Register two demo student accounts (e.g., `ananya.demo@university.edu` with **Java Lv 5, REST APIs Lv 4, MySQL Lv 4** and `rohan.demo@university.edu` with **React Lv 5, UI/UX Design Lv 4, Docker Lv 3**) — or log in with two clean student accounts you create for your academic demo.
3. Keep DevTools closed or docked neatly so the full responsive UI is legible.

---

## Required Figures (1 through 10)

| Figure | Report Caption | Exact Route / Location | Required Visible Elements in Screenshot |
|---|---|---|---|
| **Figure 1** | SkillBridge Landing / Sign-In Entry Screen | `https://skillbridge-frontend-staging.up.railway.app/login` | SkillBridge branding, Email & Password form inputs, Sign In button, link to Register (`/register`), browser address bar showing HTTPS Railway URL. |
| **Figure 2** | Student Registration Form | `https://skillbridge-frontend-staging.up.railway.app/register` | Full Name, Email, Password, Department, Academic Year, Weekly Availability Hours, Preferred Role fields, and Submit CTA. |
| **Figure 3** | Authenticated Student Dashboard | `https://skillbridge-frontend-staging.up.railway.app/dashboard` | Navigation sidebar, signed-in student header, summary metric cards (`My Skills`, `Active Projects`, `Pending Invitations`, `Best Match`), Recommended Open Projects section, and Pending Invitations card(s). |
| **Figure 4** | Student Profile & Skills Portfolio | `https://skillbridge-frontend-staging.up.railway.app/profile` | Editable/viewable profile details card plus the Skills Manager listing existing skills with proficiency levels (`1–5`), years of experience, and Add/Update/Remove controls. |
| **Figure 5** | Project Hub & Weighted Requirements Configuration | `https://skillbridge-frontend-staging.up.railway.app/projects` and `/projects/<id>` | Capture project creation form / project listing cards and the Project Detail Requirements table showing Skill Name, Min Proficiency (`1–5`), Weight, and Mandatory badge. |
| **Figure 6** | Weighted Candidate Ranking & Explanations | `/projects/<id>` -> **Matching -> Candidate Ranking** tab (logged in as project owner) | Ranked candidate cards/rows displaying weighted match score `%`, `mandatoryMet/mandatoryTotal`, skill match breakdown (`met / partial / missing`), explanation string, and `Invite` button. |
| **Figure 7** | Project Team & Student Skill-Gap Analysis | `/projects/<id>` -> **Matching -> Skill Gaps** tab | Team Readiness percentage (`%`), `met/total` requirements count, prioritized gap items (`CRITICAL`, `HIGH`, `MEDIUM`, `LOW`), potential score gain (`+%`), and remediation recommendations. |
| **Figure 8** | Incoming & Sent Team Invitations | `https://skillbridge-frontend-staging.up.railway.app/invitations` | Incoming Invitation cards (`Accept` / `Decline` buttons, role, match snapshot badge, message) and/or Sent Invitations tab (`PENDING` / `ACCEPTED` status badges, `Cancel` action). |
| **Figure 9** | Greedy Team Recommendation & Active Team Roster | `/projects/<id>` -> **Recommended Team** tab **and** `/teams` | Sequential `TeamPickStep` picks showing initial -> projected coverage (`%`), marginal gain (`+%`), and `/teams` view showing confirmed team members (`Project Lead` + joined member). |
| **Figure 10** | Railway Staging Architecture / Deployment Status | Railway Dashboard -> `skillbridge-staging` (`staging` environment) | Topology / service list showing **`skillbridge-frontend`**, **`skillbridge-web`**, and **`MySQL`** all marked **Online / Active** (keep the **Variables** tab closed so no secrets appear). |

---

## Quick Verification Before Submission
- Confirm every figure caption in `SkillBridge_Project_Report.docx` matches its inserted screenshot (`Figure 1` through `Figure 10`).
- Re-export `SkillBridge_Project_Report.pdf` after inserting images in Word (`File -> Save As -> PDF`) if you update the `.docx` with screenshots.
- Keep `https://skillbridge-frontend-staging.up.railway.app/api/health` returning HTTP `200` right before evaluation/viva.
