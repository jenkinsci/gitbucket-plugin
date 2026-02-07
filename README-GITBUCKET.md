GitBucket Jenkins Plugin — Quick README

Overview
--------
This short README explains how to wire a Jenkins Pipeline job to the GitBucket webhook provided by this plugin so pushes to GitBucket can trigger builds.

Requirements
------------
- Jenkins reachable from your GitBucket server.
- The job must be configured to use Git as SCM ("Pipeline script from SCM") so the plugin can match repository URLs.

Quick setup (single-branch Pipeline)
-----------------------------------
1. Create a new Jenkins job: New Item -> Pipeline.
2. Under "Definition" choose: "Pipeline script from SCM".
3. Under "SCM" choose: "Git" and set:
   - Repository URL: the repository clone URL from GitBucket (e.g. https://gitbucket.example.com/owner/repo.git).
   - Credentials: (if private) credentials Jenkins can use to fetch the repo.
   - Branch Specifier: e.g. */main (make sure it matches the branch pushed).
   - Script Path: path to your Jenkinsfile (default: Jenkinsfile).
4. In "Build Triggers" check: "Build when a change is pushed to GitBucket".
5. Save the job.

Webhook URL
-----------
Configure GitBucket to POST to this Jenkins endpoint:

  <JENKINS_ROOT>/gitbucket-webhook/

Examples:
- Jenkins at root: http://jenkins.example.com/gitbucket-webhook/
- Jenkins behind /jenkins: http://example.com/jenkins/gitbucket-webhook/

Testing the webhook (Windows cmd.exe curl example)
--------------------------------------------------
Replace host and repo values as needed:

curl -X POST -H "Content-Type: application/json" -d "{\"repository\":{\"clone_url\":\"https://gitbucket.example.com/owner/repo.git\"},\"pusher\":{\"name\":\"tester\"},\"ref\":\"refs/heads/main\"}" "http://jenkins.example.com/gitbucket-webhook/"

What happens
------------
When the plugin receives a webhook it finds jobs whose configured SCM URL matches the payload repo URL, runs an SCM poll for changes, and schedules the job if polling finds updates. The job page will have a "GitBucket Hook Log" action with polling output.

Troubleshooting
---------------
- If the trigger doesn’t run, verify the job's SCM URL equals the repository.clone_url in the webhook payload.
- Ensure Jenkins can fetch the repo (network/credentials).
- Check the job page left-hand menu for "GitBucket Hook Log" to view polling logs.
- If the webhook returns 404, verify the exact path includes the Jenkins context (e.g. /jenkins/ prefix).
- Multibranch Pipeline jobs are handled differently; prefer single-branch Pipeline (WorkflowJob) for this trigger. For multibranch jobs use the multibranch webhook/scan mechanism.

Next steps
----------
If you want, I can:
- Add this content into the repository README.md instead of a new file.
- Create a Job DSL snippet or example Jenkinsfile wired to this plugin.
- Provide a ready-to-post sample webhook payload tailored to one of your repo URLs.

