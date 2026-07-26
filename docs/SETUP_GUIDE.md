# Setup guide — VS Code, Git, GitHub and Copilot

Start to finish, in order. Roughly 30 minutes.

---

## 0. What you need installed

| Tool | Check it works | If missing |
|---|---|---|
| **JDK 21** | `java -version` → `21.x` | [Adoptium Temurin 21](https://adoptium.net/) |
| **Maven 3.9+** | `mvn -version` | `brew install maven` / [maven.apache.org](https://maven.apache.org/download.cgi) |
| **Node 20+** | `node -v` | [nodejs.org](https://nodejs.org/) (LTS) |
| **Git** | `git --version` | you have this already |
| **VS Code** | it opens | you have this already |
| **Chrome/Chromium** | for the frontend tests | you probably have this |

On Windows, run everything below in **Git Bash**, not PowerShell — the scripts are bash.

If `java -version` shows something other than 21, set `JAVA_HOME` to your JDK 21 install before
running Maven. This is the single most common cause of a confusing first-build failure.

---

## 1. Tell Git who you are

Once per machine. Use the email attached to your GitHub account, or commits won't link to your
profile.

```bash
git config --global user.name "Akshita Maheshwari"
git config --global user.email "your-github-email@example.com"
git config --global init.defaultBranch main
git config --global core.autocrlf input      # Windows only
```

Verify: `git config --global --list`

---

## 2. Unzip and open in VS Code

```bash
cd ~/Desktop            # or wherever you want it
unzip chubb-claims-platform.zip
cd claims
code .
```

VS Code will show a notification: **"This workspace has extension recommendations."** Click
**Install All**. That installs, from `.vscode/extensions.json`:

- **Extension Pack for Java** — language support, test runner, debugger
- **Spring Boot Extension Pack** — run Spring Boot from the sidebar
- **Angular Language Service** — template type-checking and autocomplete
- **GitHub Copilot** + **Copilot Chat**
- **GitLens** — inline commit attribution
- **EditorConfig** — enforces `.editorconfig`

Java takes a minute or two to index the first time. Wait for the spinner in the status bar to stop
before running anything.

---

## 3. Run the tests — do this before anything else

This is the most important step in this guide.

```bash
cd backend
mvn test
```

**Expect this to fail the first time.** The code was written without a Maven build available, so
only the pure-Java domain layer was compile-verified. What you'll likely see:

| Error | Fix |
|---|---|
| `cannot find symbol` on a method | The caller and the method disagree on a signature. Match them. |
| `package ... does not exist` | Missing import — VS Code's lightbulb fixes it, or `Ctrl/Cmd+.` |
| Dependency download failure | Network. Re-run; Maven resumes. |
| `Fatal error compiling: invalid target release: 21` | `JAVA_HOME` points at the wrong JDK. |

Fix them one at a time, re-running `mvn test` after each. This is normal work, and — importantly —
**it is journal material**. Every fix you make is a line you now genuinely own.

Then the full gate and the frontend:

```bash
mvn verify                    # tests + 90% line / 80% branch coverage gate
cd ../frontend
npm install
npm test
```

If Karma can't find a browser: `export CHROME_BIN=$(which google-chrome)` (or `chromium`).

Or run everything at once: `./scripts/verify-all.sh`

---

## 4. Run the application

Two terminals in VS Code (`Ctrl+\`` to open one, then the split icon):

```bash
# Terminal 1
cd backend && mvn spring-boot:run

# Terminal 2
cd frontend && npm start
```

Open <http://localhost:4200>. Use the role switcher in the header to move between the claimant and
the officer.

Or press **F5** in VS Code and pick **Full stack** — `.vscode/launch.json` starts both with
debuggers attached, so you can set breakpoints in `Claim.java`.

Worth opening during the demo:
- Swagger UI: <http://localhost:8080/swagger-ui.html>
- H2 console: <http://localhost:8080/h2-console> (JDBC `jdbc:h2:mem:claims`, user `sa`, no password)

That second one is where you run `SELECT event_type FROM outbox_event ORDER BY id` and show the
panel eight lifecycle events in order. It's the strongest moment in the walkthrough.

---

## 5. Create the local repository

```bash
cd /path/to/claims
./scripts/git-init.sh
```

This creates ~23 commits in build order — domain first, tests alongside, adapters after, frontend
last. The brief asks for *meaningful commit history*, and a single "initial commit" containing
everything tells the panel nothing about how you sequenced the work.

Check it: `git log --oneline`

**From here on, commit as you go.** Each fix you make in step 3 is its own commit:

```bash
git add backend/src/main/java/com/chubb/claims/domain/Claim.java
git commit -m "fix(domain): correct reserve adjustment signature"
```

Small commits with real messages. `git commit -m "fixes"` is a wasted signal.

---

## 6. Create the GitHub repository

**On github.com:**

1. Top right **+** → **New repository**
2. Owner: `AkshitaMaheshwari06`
3. Name: `chubb-claims-platform`
4. **Private** ← the assessment is not yours to publish. Add the Chubb reviewer as a collaborator
   when you submit (Settings → Collaborators), or the recruiter will tell you where to send it.
5. **Do not** tick "Add a README", "Add .gitignore", or "Choose a license". The repo already has
   them, and initialising creates a conflicting commit you'd have to merge.
6. **Create repository**

---

## 7. Push

GitHub's next screen shows the commands. Yours:

```bash
git remote add origin https://github.com/AkshitaMaheshwari06/chubb-claims-platform.git
git push -u origin main
```

**Authentication:** GitHub stopped accepting passwords over HTTPS in 2021. Two options:

**Personal access token (quickest)**
1. GitHub → your avatar → **Settings** → **Developer settings** → **Personal access tokens** →
   **Tokens (classic)** → **Generate new token (classic)**
2. Note: "chubb assessment", expiry 30 days, tick the **`repo`** scope
3. Generate, and **copy it now** — it is shown once
4. When Git prompts for a password, paste the token

**Or let VS Code handle it:** click **Publish Branch** in the Source Control panel and sign in
through the browser. VS Code stores the credential for you.

Verify by reloading the repo page. `-u` sets the upstream, so after this it's just `git push`.

---

## 8. Day-to-day Git in VS Code

The **Source Control** panel is the third icon in the left sidebar (`Ctrl/Cmd+Shift+G`).

| Task | How |
|---|---|
| See what changed | Click a file — VS Code opens a side-by-side diff |
| Stage a file | **+** next to it |
| Stage part of a file | Select the lines in the diff → right-click → **Stage Selected Ranges** |
| Commit | Type the message in the box → **Ctrl/Cmd+Enter** |
| Push | **Sync Changes**, or the ↻ in the status bar |
| Who wrote this line | GitLens shows it inline as you move the cursor |
| Undo the last commit, keep the changes | `git reset --soft HEAD~1` |

Stage-selected-ranges is genuinely useful for keeping commits focused when you've fixed two
unrelated things in one file.

---

## 9. Getting real value out of Copilot

Copilot is already configured for this repo. That's the part most people skip and it's where most
of the quality comes from.

### The file that does the work

`.github/copilot-instructions.md` is read automatically on **every** suggestion in this repository.
You don't reference it, you don't paste it, it costs nothing per request. It already tells Copilot:

- `domain/` takes no framework imports
- Money is always `Money`, never a bare `BigDecimal`
- Time is always an injected `Clock`
- Never `kafkaTemplate.send()` from a service
- Never re-implement the state machine in TypeScript
- Fakes, not mocks, for the ports
- No Lombok, no field injection

**This is the token-efficiency answer.** Constraints stated once in a file beat re-typing them in
every prompt — and Copilot stops suggesting the things you'd only have to delete.

Add to it as you go. If you correct Copilot twice on the same thing, that correction belongs in
the file.

### Inline suggestions

| Key | Does |
|---|---|
| `Tab` | Accept |
| `Esc` | Dismiss |
| `Alt/Option + ]` and `[` | Cycle alternatives |
| `Ctrl/Cmd + →` | Accept one word only |
| `Ctrl/Cmd + Enter` | Open a panel of ten suggestions |

**The trick that actually works:** write the comment first, then let it complete.

```java
// Approving above the standing reserve raises the reserve first, so exposure never
// understates a liability we have already agreed to.
```

Copilot reads the open file and your recent edits, so a precise comment above the cursor is a
prompt. A vague method name is not.

**Best use in this repo: write the test first.** Copilot is unusually good at implementing against
a test that already exists, because the test removes the ambiguity. That is also TDD, which the
recruiter flagged as essential — the two line up.

### Copilot Chat (`Ctrl/Cmd + Shift + I`)

Use `#file` and `@workspace` so it reads real code instead of guessing:

```
#file:Claim.java Where has business logic leaked out of this aggregate into
ClaimApplicationService? Quote the lines.
```

```
@workspace List every place a failure would be silent — where something goes wrong and
neither a user nor a log would show it.
```

```
#file:ClaimStatus.java I'm adding a WITHDRAWN state for claimants who cancel. What
breaks? Check the transition table, the repository filters, and the exposure calculation.
```

Slash commands, in the editor: `/tests` on a selected class, `/fix` on an error, `/explain` on
code you're about to defend to the panel.

### The review prompts — run these before you submit

These are worth more than any generation prompt. They're in `docs/PROMPTS.md`:

```
I'm going to be asked "why not microservices?" and "why not CQRS?" by a hiring panel.
Argue the opposite of what I built, as strongly as you can. Where is my reasoning weakest?
```

```
#file:Claim.java Explain this class to me as if I have to defend every line to a panel
in an hour. What would you attack?
```

That first one already changed ADR-004 during the build — the original justification was "no time",
which is weak. The stronger version names the seam, the migration path, and a measurable trigger.

### What not to do with Copilot

- **Don't accept code you can't explain.** The brief: *"You sign off every line you submit — the
  panel will probe anything you cannot defend."* An unexplainable suggestion is a liability.
- **Don't let it write the journal.** `docs/AI_JOURNAL.md` has to be yours. A journal you didn't
  live won't survive fifteen minutes of questions.
- **Don't paste the whole file into chat** when `#file:` does it for you.

---

## 10. Before you submit — checklist

- [ ] `mvn verify` passes, coverage gate green
- [ ] `npm test` passes
- [ ] App starts from a clean checkout with only the README's commands
- [ ] `git log --oneline` reads as a story
- [ ] `docs/AI_JOURNAL.md` rewritten in your own words, with your actual fixes from step 3
- [ ] You've read `Claim.java` and `ClaimStatus.java` end to end — ~350 lines, the whole domain
- [ ] You've run through `docs/WALKTHROUGH.md` out loud once, including the demo
- [ ] Repo is **private**, reviewer has access
- [ ] `git status` is clean and everything is pushed

---

## Troubleshooting

| Symptom | Cause | Fix |
|---|---|---|
| `invalid target release: 21` | Wrong JDK | Set `JAVA_HOME` to JDK 21 |
| `Port 8080 already in use` | Something else is running | `lsof -ti:8080 \| xargs kill` |
| Angular can't reach the API | Backend not up | Start it first; `proxy.conf.json` routes `/api` to :8080 |
| Karma: `No binary for Chrome` | Launcher can't find it | `export CHROME_BIN=$(which google-chrome)` |
| VS Code shows Java errors everywhere | Indexing incomplete | Wait, or `Ctrl/Cmd+Shift+P` → **Java: Clean Language Server Workspace** |
| `remote: Support for password authentication was removed` | Using a password | Use a personal access token (step 7) |
| `Updates were rejected` on first push | You initialised the repo on GitHub | `git pull --rebase origin main`, then push |
