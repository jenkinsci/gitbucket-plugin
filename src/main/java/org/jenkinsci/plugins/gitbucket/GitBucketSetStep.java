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