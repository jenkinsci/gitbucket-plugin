GitBucket Jenkins Plugin — Documentation

This DOCUMENTATION.md describes the GitBucket Jenkins plugin source in this repository, the changes made to support Pipeline (Workflow) jobs, the new Pipeline step, how to build and install the plugin (.hpi), and how to use the trigger and property from a Jenkinsfile.

Repository layout (relevant files)
- src/main/java/org/jenkinsci/plugins/gitbucket/
  - GitBucketPushTrigger.java
  - GitBucketProjectProperty.java
  - GitBucketRepositoryBrowser.java
  - GitBucketSetStep.java (new) — Pipeline step to set the project property at runtime
  - GitBucketWebHook.java
  - ... other plugin classes and tests
- src/main/resources/
  - index.jelly
  - help and config jelly templates
- pom.xml — Maven build configuration
- target/ — build outputs (not committed)

High-level overview
- Purpose: Integrate GitBucket (self-hosted Git service) with Jenkins by providing
  - a repository browser
  - a project property (URL + sidebar link)
  - a push trigger that schedules a build when GitBucket sends a webhook
  - (new) a Pipeline-friendly step to set the project property at runtime
- Pipeline support: The push trigger descriptor was adapted so the trigger is
  available for Pipeline jobs. Additionally, `GitBucketSetStep` was added to let
  pipelines set the GitBucket project property programmatically.

Key classes and responsibilities
- GitBucketPushTrigger (src/main/java/.../GitBucketPushTrigger.java)
  - Trigger<Job<?, ?>> subclass that responds to GitBucket webhook payloads.
  - It polls the job's SCM (if supported) and schedules a build when changes are
    detected.
  - Creates a GitBucketPushCause and optionally a RevisionParameterAction when
    configured to pass-through the last commit.
  - Descriptor change: previously limited to AbstractProject; now Descriptor.isApplicable(...) returns `item instanceof hudson.model.Job` so Pipeline (WorkflowJob) and other modern Job types are supported.

- GitBucketProjectProperty (src/main/java/.../GitBucketProjectProperty.java)
  - Job property that stores the GitBucket repository URL and a boolean flag to enable
    a sidebar link to the GitBucket repo.
  - Annotated with @Symbol("gitbucket") so it is accessible by symbol in Pipeline `properties([...])` calls.
  - Usage: visible in Job configuration UI; programmatically attachable via the properties step or the new Pipeline step.

- GitBucketRepositoryBrowser (src/main/java/.../GitBucketRepositoryBrowser.java)
  - Implements GitRepositoryBrowser for GitBucket; provides links for changesets, diffs, and files.

- GitBucketSetStep (src/main/java/.../GitBucketSetStep.java)
  - New Pipeline Step. Function name / symbol: `gitbucketProperty`.
  - Purpose: set the GitBucket project property (URL and linkEnabled) on the current job at runtime.
  - Data-bound fields:
    - url (constructor parameter)
    - linkEnabled (DataBoundSetter)
  - Required context: Run (so it must be invoked from a running build)
  - Implementation: obtains the Run from StepContext, derives the parent Job, and calls `job.addProperty(new GitBucketProjectProperty(url, linkEnabled))`.
  - Notes: this step mutates job config (adds/updates a JobProperty). Ensure the pipeline has permission to change job configuration in your environment.

Contracts / API (mini-contracts)
- GitBucketSetStep
  - Input: url (String), optional linkEnabled (boolean)
  - Output: sets the Job property (no return value from the step)
  - Error modes: throws/marks step as failed if the step context doesn't provide a Run or we cannot access the job.
  - Success criteria: job.getProperty(GitBucketProjectProperty.class) reflects the provided URL and linkEnabled.

- GitBucketPushTrigger
  - Input: GitBucket webhook payload (handled by GitBucketWebHook endpoint), attached to Job
  - Output: schedules builds when SCM polling reports changes
  - Error modes: logs and skips schedule if job doesn't support SCM polling

Edge cases and considerations
- Jobs that manage their configuration via Jenkinsfile (Pipeline script from SCM)
  - If the job is configured from a Jenkinsfile, changes to the job configuration via UI or programmatic means may be overwritten when the Jenkinsfile is re-read.
  - Use a Jenkinsfile to declare triggers and properties (see examples below) for persistent configuration.

- Multibranch pipeline jobs
  - Multibranch projects behave differently (branch indexing, SCMSource trait). If you need cross-branch behavior or a trait to add GitBucket-specific behavior to SCMSource, consider implementing an SCMSource trait for multibranch support later.

- Permissions and security
  - The Pipeline step `gitbucketProperty` modifies job configuration. Make sure your Jenkins security settings and pipeline script approval policy permit this.
  - If your Jenkins uses sandboxed Pipeline scripts, you may need to approve the step/class or run it outside the sandbox.

Usage examples

1) Declarative/Scripted pipeline: add the GitBucket push trigger via Jenkinsfile (recommended for jobs from SCM):

```groovy
properties([
  pipelineTriggers([
    [
      $class: 'org.jenkinsci.plugins.gitbucket.GitBucketPushTrigger',
      passThroughGitCommit: true // or false
    ]
  ])
])

pipeline {
  agent any
  stages {
    stage('Build') {
      steps {
        echo "Hello, GitBucket!"
      }
    }
  }
}
```

2) Set project property (link) from inside a Pipeline run (adds/updates the job property):

```groovy
pipeline {
  agent any
  stages {
    stage('Set GitBucket property') {
      steps {
        // use the Pipeline step added in this plugin
        gitbucketProperty url: 'https://gitbucket.example.com/org/repo', linkEnabled: true
      }
    }
  }
}
```

3) Use the `properties` step to set the GitBucketProjectProperty by symbol (descriptor annotated with @Symbol("gitbucket")):

```groovy
pipeline {
  agent any
  stages {
    stage('Configure property') {
      steps {
        properties([gitbucket(url: 'https://gitbucket.example.com/org/repo', linkEnabled: true)])
      }
    }
  }
}
```

Build and package (produce .hpi)
- To build the plugin and produce an HPI file (Windows cmd):

```cmd
cd /d C:\Users\MeijSandbox\Documents\GitHub\gitbucket-plugin
mvn -DskipTests package
```

- Resulting artifact: target\gitbucket.hpi

Run unit tests (full build)
- To run tests (can take longer):

```cmd
cd /d C:\Users\MeijSandbox\Documents\GitHub\gitbucket-plugin
mvn package
```

Troubleshooting tests
- A failing Jelly test may indicate a missing Jelly header (<?jelly escape-by-default='true'?>) at the top of a resource template. The repository's index.jelly was updated to include the header to satisfy the Jelly tests.

Development notes
- POM: contains dependencies for Jenkins plugin development, including `workflow-step-api` and `workflow-job` to build Pipeline support.
- When adding new Pipeline steps, ensure the step descriptor has a unique function name and/or a @Symbol annotation for nicer DSL.
- When modifying behavior that schedules runs, prefer reflection-guarded schedule logic (the plugin already uses reflection to call scheduleBuild2 variants to support multiple job types).

Change log (high-level)
- Added: `GitBucketSetStep` (Pipeline step - gitbucketProperty).
- Modified: `GitBucketPushTrigger.DescriptorImpl.isApplicable` to return `item instanceof Job` so the trigger is available for Pipeline jobs.
- Fixed: added Jelly header to src/main/resources/index.jelly to satisfy test suite checks.

Contributing
- If you want to add Multibranch/SCMSource support (automatic trait for multibranch), propose a design and I can help implement it.
- Add unit tests for any new step or behavior and run `mvn test`/`mvn package`.

Contact / Questions
- If you want me to:
  - Add unit tests for the new `GitBucketSetStep` (I can implement and run them),
  - Add Multibranch SCMSource trait support (design + implementation), or
  - Prepare a release (version bump + changelog + tag),
  - Help install the generated HPI remotely via CLI or PowerShell — tell me which and I will proceed.


-- End of DOCUMENTATION.md
