/*
 * The MIT License
 *
 * Copyright (c) 2013 Seiji Sogabe
 * Copyright (c) 2026 Meij Racpan
 *
 * This file is part of a fork/continuation of the original GitBucket Jenkins plugin
 * originally authored by Seiji Sogabe. This fork contains continued development by
 * Meij Racpan.
 *
 * Permission is hereby granted, free of charge, to any person obtaining a copy
 * of this software and associated documentation files (the "Software"), to deal
 * in the Software without restriction, including without limitation the rights
 * to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
 * copies of the Software, and to permit persons to whom the Software is
 * furnished to do so, subject to the following conditions:
 *
 * The above copyright notice and this permission notice shall be included in
 * all copies or substantial portions of the Software.
 *
 * THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
 * IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
 * FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
 * AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
 * LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
 * OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN
 * THE SOFTWARE.
 */
package org.jenkinsci.plugins.gitbucket;

import hudson.Extension;
import hudson.Util;
import hudson.console.AnnotatedLargeText;
import hudson.model.Action;
import hudson.model.AbstractProject;
import hudson.model.Item;
import hudson.model.Job;
import hudson.model.Queue;
import hudson.plugins.git.RevisionParameterAction;
import hudson.scm.PollingResult;
import hudson.triggers.SCMTrigger.SCMTriggerCause;
import jenkins.triggers.SCMTriggerItem;
import hudson.triggers.Trigger;
import hudson.triggers.TriggerDescriptor;
import hudson.util.SequentialExecutionQueue;
import hudson.util.StreamTaskListener;
import java.io.File;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.Charset;
import java.text.DateFormat;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.logging.Level;
import java.util.logging.Logger;
import jenkins.model.Jenkins.MasterComputer;
import hudson.model.Computer;
import hudson.model.Cause;
import hudson.model.CauseAction;
import jenkins.model.Jenkins;
import org.apache.commons.jelly.XMLOutput;
import org.jenkinsci.plugins.gitbucket.GitBucketPushRequest.Commit;
import org.kohsuke.stapler.DataBoundConstructor;

/**
 * Triggers a build when we receive a GitBucket WebHook.
 *
 * @author sogabe
 */
public class GitBucketPushTrigger extends Trigger<Job<?, ?>> {

    private boolean passThroughGitCommit;

    public GitBucketPushTrigger() {
        this.passThroughGitCommit = false;
    }

    @DataBoundConstructor
    public GitBucketPushTrigger(boolean passThroughGitCommit) {
        this.passThroughGitCommit = passThroughGitCommit;
    }

    public boolean isPassThroughGitCommit() {
        return passThroughGitCommit;
    }

    public void onPost(final GitBucketPushRequest req) {
        getDescriptor().queue.execute(new Runnable() {
            private boolean polling() {
                try {
                    StreamTaskListener listener = new StreamTaskListener(getLogFile());

                    try {
                        PrintStream logger = listener.getLogger();

                        long start = System.currentTimeMillis();
                        logger.println("Started on "
                                + DateFormat.getDateTimeInstance().format(new Date()));
                        boolean result;
                        if (job instanceof SCMTriggerItem) {
                            SCMTriggerItem scmTriggerItem = (SCMTriggerItem) job;
                            PollingResult pollingResult = scmTriggerItem.poll(listener);
                            result = pollingResult.hasChanges();
                        } else if (job instanceof AbstractProject) {
                            result = ((AbstractProject<?, ?>) job).poll(listener).hasChanges();
                        } else {
                            logger.println("Job does not support SCM polling: " + job.getFullName());
                            return false;
                        }
                        logger.println("Done. Took "
                                + Util.getTimeSpanString(System.currentTimeMillis() - start));

                        if (result) {
                            logger.println("Changes found");
                        } else {
                            logger.println("No changes");
                        }

                        return result;
                    } catch (Error e) {
                        e.printStackTrace(listener.error("Failed to record SCM polling"));
                        LOGGER.log(Level.SEVERE, "Failed to record SCM polling", e);
                        throw e;
                    } catch (RuntimeException e) {
                        e.printStackTrace(listener.error("Failed to record SCM polling"));
                        LOGGER.log(Level.SEVERE, "Failed to record SCM polling", e);
                        throw e;
                    } finally {
                        listener.closeQuietly();
                    }
                } catch (IOException e) {
                    LOGGER.log(Level.SEVERE, "Failed to record SCM polling", e);
                }

                return false;
            }

            @Override
            public void run() {
                LOGGER.log(Level.INFO, "{0} triggered.", job.getName());
                if (polling()) {
                    String name = " #" + job.getNextBuildNumber();
                    GitBucketPushCause cause = createGitBucketPushCause(req);
                    Action[] actions = createActions(req);
                    int quietPeriod = getQuietPeriodFor(job);
                    if (scheduleJob(job, quietPeriod, cause, actions)) {
                        LOGGER.log(Level.INFO, "SCM changes detected in {0}. Triggering {1}",
                                new String[]{job.getName(), name});
                    } else {
                        LOGGER.log(Level.INFO, "SCM changes detected in {0}. Job is already in the queue.",
                                job.getName());
                    }
                }
            }

            private GitBucketPushCause createGitBucketPushCause(GitBucketPushRequest req) {
                GitBucketPushCause cause;
                String triggeredByUser = req.getPusher().getName();
                try {
                    cause = new GitBucketPushCause(triggeredByUser, getLogFile());
                } catch (IOException ex) {
                    cause = new GitBucketPushCause(triggeredByUser);
                }
                return cause;
            }

            private Action[] createActions(GitBucketPushRequest req) {
                List<Action> actions = new ArrayList<Action>();

                if (passThroughGitCommit) {
                    Commit lastCommit = req.getLastCommit();
                    actions.add(new RevisionParameterAction(lastCommit.getId(), false));
                }

                return actions.toArray(new Action[0]);
            }
        });
    }

    private int getQuietPeriodFor(Job<?, ?> job) {
        if (job instanceof AbstractProject) {
            return ((AbstractProject<?, ?>) job).getQuietPeriod();
        }
        try {
            java.lang.reflect.Method m = job.getClass().getMethod("getQuietPeriod");
            Object value = m.invoke(job);
            if (value instanceof Integer) {
                return (Integer) value;
            }
        } catch (ReflectiveOperationException e) {
            LOGGER.log(Level.FINE, "Failed to get quiet period from job: {0}", job.getName());
        }
        return Jenkins.get().getQuietPeriod();
    }

    private boolean scheduleJob(Job<?, ?> job, int quietPeriod, Cause cause, Action[] actions) {
        try {
            java.lang.reflect.Method m = job.getClass().getMethod("scheduleBuild2",
                    int.class, Cause.class, Action[].class);
            Object result = m.invoke(job, quietPeriod, cause, actions);
            return result != null;
        } catch (ReflectiveOperationException e) {
            LOGGER.log(Level.FINE, "scheduleBuild2(int, Cause, Action...) not available for {0}", job.getName());
        }

        List<Action> actionList = new ArrayList<Action>();
        actionList.add(new CauseAction(cause));
        Collections.addAll(actionList, actions);

        try {
            java.lang.reflect.Method m = job.getClass().getMethod("scheduleBuild2",
                    int.class, Action[].class);
            Object result = m.invoke(job, quietPeriod, actionList.toArray(new Action[0]));
            return result != null;
        } catch (ReflectiveOperationException e) {
            LOGGER.log(Level.FINE, "scheduleBuild2(int, Action...) not available for {0}", job.getName());
        }

        try {
            Queue queue = Jenkins.get().getQueue();
            java.lang.reflect.Method m = queue.getClass().getMethod("schedule2",
                    Queue.Task.class, int.class, Action[].class);
            Object result = m.invoke(queue, (Queue.Task) job, quietPeriod, actionList.toArray(new Action[0]));
            return result != null;
        } catch (ReflectiveOperationException e) {
            LOGGER.log(Level.WARNING, "Failed to schedule job {0} via queue", job.getName());
            return false;
        }
    }

    public static class GitBucketPushCause extends SCMTriggerCause {

        private final String pushedBy;

        public GitBucketPushCause(String pushedBy) {
            this(pushedBy, "");
        }

        public GitBucketPushCause(String pushedBy, File logFile) throws IOException {
            super(logFile);
            this.pushedBy = pushedBy;
        }

        public GitBucketPushCause(String pushedBy, String pollingLog) {
            super(pollingLog);
            this.pushedBy = pushedBy;
        }

        @Override
        public String getShortDescription() {
            if (pushedBy == null) {
                return "Started by GitBucket push";
            } else {
                return String.format("Started by GitBucket push by %s", pushedBy);
            }
        }
    }

    @Override
    public Collection<? extends Action> getProjectActions() {
        return Collections.singletonList(new GitBucketWebHookPollingAction());
    }

    public class GitBucketWebHookPollingAction implements Action {

        public Job<?, ?> getOwner() {
            return job;
        }

        @Override
        public String getIconFileName() {
            return "/plugin/gitbucket/images/24x24/gitbucket-log.png";
        }

        @Override
        public String getDisplayName() {
            return "GitBucket Hook Log";
        }

        @Override
        public String getUrlName() {
            return "GitBucketPollLog";
        }

        public String getLog() throws IOException {
            return Util.loadFile(getLogFile());
        }

        public void writeLogTo(XMLOutput out) throws IOException {
            new AnnotatedLargeText<GitBucketWebHookPollingAction>(
                    getLogFile(), Charset.defaultCharset(), true, this).writeHtmlTo(0, out.asWriter());
        }
    }

    @Override
    public DescriptorImpl getDescriptor() {
        return (DescriptorImpl) super.getDescriptor();
    }

    public File getLogFile() {
        return new File(job.getRootDir(), "gitbucket-polling.log");
    }

    @Extension
    public static class DescriptorImpl extends TriggerDescriptor {

        private transient final SequentialExecutionQueue queue
                = new SequentialExecutionQueue(Computer.threadPoolForRemoting);

        public DescriptorImpl() {
            super(GitBucketPushTrigger.class);
        }

        @Override
        public boolean isApplicable(Item item) {
            // Allow AbstractProject (Freestyle, Matrix) and modern Pipeline jobs (WorkflowJob)
            // WorkflowJob extends hudson.model.Job, so checking for Job covers Pipelines and others.
            return item instanceof Job;
        }

        @Override
        public String getDisplayName() {
            return "Build when a change is pushed to GitBucket";
        }

        @Override
        public String getHelpFile() {
            return "/plugin/gitbucket/help/help-trigger.html";
        }
    }

    private static final Logger LOGGER = Logger.getLogger(GitBucketPushTrigger.class.getName());
}