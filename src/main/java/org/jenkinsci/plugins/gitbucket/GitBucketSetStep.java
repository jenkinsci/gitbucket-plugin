package org.jenkinsci.plugins.gitbucket;

import hudson.Extension;
import hudson.model.Job;
import hudson.model.Run;
import org.jenkinsci.Symbol;
import org.kohsuke.stapler.DataBoundConstructor;
import org.jenkinsci.plugins.workflow.steps.Step;
import org.jenkinsci.plugins.workflow.steps.StepContext;
import org.jenkinsci.plugins.workflow.steps.StepDescriptor;
import org.jenkinsci.plugins.workflow.steps.StepExecution;
import org.kohsuke.stapler.DataBoundSetter;
import java.util.Collections;
import java.util.Set;

/**
 * Pipeline step to set GitBucket project property on the current job.
 */
public class GitBucketSetStep extends Step {

    private final String url;
    private boolean linkEnabled = true;

    @DataBoundConstructor
    public GitBucketSetStep(String url) {
        this.url = url;
    }

    public String getUrl() {
        return url;
    }

    public boolean isLinkEnabled() {
        return linkEnabled;
    }

    @DataBoundSetter
    public void setLinkEnabled(boolean linkEnabled) {
        this.linkEnabled = linkEnabled;
    }

    @Override
    public StepExecution start(StepContext context) throws Exception {
        return new Execution(this, context);
    }

    public static class Execution extends StepExecution {

        private static final long serialVersionUID = 1L;
        private final transient GitBucketSetStep step;

        protected Execution(GitBucketSetStep step, StepContext context) {
            super(context);
            this.step = step;
        }

        @Override
        public boolean start() throws Exception {
            try {
                Run<?, ?> run = getContext().get(Run.class);
                if (run == null) {
                    throw new IllegalStateException("No running build context available");
                }
                Job<?, ?> job = run.getParent();
                if (job == null) {
                    throw new IllegalStateException("Cannot find parent job for the current build");
                }
                // add or replace the GitBucketProjectProperty
                GitBucketProjectProperty prop = new GitBucketProjectProperty(step.getUrl(), step.isLinkEnabled());
                job.addProperty(prop);
                getContext().onSuccess(null);
            } catch (Throwable t) {
                getContext().onFailure(t);
            }
            return true;
        }

        @Override
        public void stop(Throwable cause) throws Exception {
            // nothing to stop; this step runs synchronously
        }
    }

    @Extension
    @Symbol("gitbucketProperty")
    public static class DescriptorImpl extends StepDescriptor {

        @Override
        public Set<Class<?>> getRequiredContext() {
            return Collections.unmodifiableSet(Collections.singleton(Run.class));
        }

        @Override
        public String getFunctionName() {
            return "gitbucketProperty";
        }

        @Override
        public String getDisplayName() {
            return "Set GitBucket project property on the current job";
        }
    }
}