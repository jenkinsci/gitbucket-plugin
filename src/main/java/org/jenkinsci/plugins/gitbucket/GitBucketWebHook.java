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
import hudson.model.AbstractProject;
import hudson.model.Job;
import hudson.model.UnprotectedRootAction;
import hudson.plugins.git.GitSCM;
import hudson.scm.SCM;
import hudson.security.ACL;
import hudson.security.csrf.CrumbExclusion;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.logging.Level;
import java.util.logging.Logger;
import javax.servlet.FilterChain;
import javax.servlet.ServletException;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import jenkins.model.Jenkins;
import net.sf.json.JSONObject;
import org.acegisecurity.Authentication;
import org.acegisecurity.context.SecurityContextHolder;
import org.eclipse.jgit.transport.RemoteConfig;
import org.eclipse.jgit.transport.URIish;
import org.jenkinsci.plugins.multiplescms.MultiSCM;
import org.kohsuke.stapler.StaplerRequest;
import org.kohsuke.stapler.interceptor.RequirePOST;
import jenkins.triggers.SCMTriggerItem;

/**
 * Receives GitBucket WebHook.
 *
 * @author sogabe
 */
@Extension
public class GitBucketWebHook implements UnprotectedRootAction {

    public static final String WEBHOOK_URL = "gitbucket-webhook";

    @Override
    public String getIconFileName() {
        return null;
    }

    @Override
    public String getDisplayName() {
        return null;
    }

    @Override
    public String getUrlName() {
        return WEBHOOK_URL;
    }

    @RequirePOST
    public void doIndex(StaplerRequest req) {
        String event = req.getHeader("X-Github-Event");
        LOGGER.log(Level.FINE, "WebHook called. event: {0}", event);
        if (!"push".equals(event)) {
            LOGGER.log(Level.FINE, "Only push event can be accepted.");
            return;
        }

        String payload = req.getParameter("payload");
        if (payload == null) {
            throw new IllegalArgumentException(
                    "Not intended to be browsed interactively (must specify payload parameter)");
        }

        processPayload(payload);
    }

    private void processPayload(String payload) {
        JSONObject json = JSONObject.fromObject(payload);
        LOGGER.log(Level.FINE, "payload: {0}", json.toString(4));

        GitBucketPushRequest req = GitBucketPushRequest.create(json);
        String repositoryUrl = getRepositoryUrl(req);
        if (repositoryUrl == null) {
            LOGGER.log(Level.WARNING, "No repository url found.");
            return;
        }

        Authentication old = SecurityContextHolder.getContext().getAuthentication();
        SecurityContextHolder.getContext().setAuthentication(ACL.SYSTEM);
        try {
            for (Job<?, ?> job : Jenkins.get().getAllItems(Job.class)) {
                GitBucketPushTrigger trigger = getTrigger(job);
                if (trigger == null) {
                    continue;
                }
                List<String> urls = RepositoryUrlCollector.collect(job);
                if (urls.contains(repositoryUrl.toLowerCase())) {
                    trigger.onPost(req);
                }
            }
        } finally {
            SecurityContextHolder.getContext().setAuthentication(old);
        }
    }

    private GitBucketPushTrigger getTrigger(Job<?, ?> job) {
        try {
            java.lang.reflect.Method m = job.getClass().getMethod("getTriggers");
            Object result = m.invoke(job);
            if (result instanceof Map) {
                Map<?, ?> triggers = (Map<?, ?>) result;
                for (Object t : triggers.values()) {
                    if (t instanceof GitBucketPushTrigger) {
                        return (GitBucketPushTrigger) t;
                    }
                }
            }
        } catch (ReflectiveOperationException e) {
            LOGGER.log(Level.FINE, "Failed to get triggers from job: {0}", job.getName());
        }
        return null;
    }

    private String getRepositoryUrl(GitBucketPushRequest req) {
        // current gutbucket returns "clone_url", but old one returs "url",
        // so we check both for compatbility older than gitbucket 3.1
        String url = req.getRepository().getUrl();
        // gitbucket 3.1 or later
        String cloneUrl = req.getRepository().getCloneUrl();
        return (cloneUrl != null) ? cloneUrl : url;
    }

    private static class RepositoryUrlCollector {

        public static List<String> collect(Job<?, ?> job) {
            List<String> urls = new ArrayList<String>();
            if (job instanceof SCMTriggerItem) {
                SCMTriggerItem scmTriggerItem = (SCMTriggerItem) job;
                for (SCM scm : scmTriggerItem.getSCMs()) {
                    urls.addAll(collectFromScm(scm));
                }
            } else if (job instanceof AbstractProject) {
                SCM scm = ((AbstractProject<?, ?>) job).getScm();
                urls.addAll(collectFromScm(scm));
            }
            return urls;
        }

        private static List<String> collectFromScm(SCM scm) {
            List<String> urls = new ArrayList<String>();
            if (scm instanceof GitSCM) {
                urls.addAll(collect((GitSCM) scm));
            } else if (Jenkins.get().getPlugin("multiple-scms") != null
                    && scm instanceof MultiSCM) {
                MultiSCM multiSCM = (MultiSCM) scm;
                List<SCM> scms = multiSCM.getConfiguredSCMs();
                for (SCM s : scms) {
                    if (s instanceof GitSCM) {
                        urls.addAll(collect((GitSCM) s));
                    }
                }
            }
            return urls;
        }

        private static List<String> collect(GitSCM scm) {
            List<String> urls = new ArrayList<String>();
            for (RemoteConfig config : scm.getRepositories()) {
                for (URIish uri : config.getURIs()) {
                    uri = uri.setUser(null).setPass(null); // ignore user and password
                    String u = uri.toString();
                    urls.add(u.trim().toLowerCase());
                }
            }
            return urls;
        }
    }

    @Extension
    public static class GitBucketWebHookCrumbExclusion extends CrumbExclusion {

        @Override
        public boolean process(HttpServletRequest req, HttpServletResponse resp,
                FilterChain chain) throws IOException, ServletException {
            String pathInfo = req.getPathInfo();
            if (pathInfo != null && pathInfo.equals(getExclusionPath())) {
                chain.doFilter(req, resp);
                return true;
            }
            return false;
        }

        private String getExclusionPath() {
            return '/' + WEBHOOK_URL + '/';
        }
    }

    private static final Logger LOGGER = Logger.getLogger(GitBucketWebHook.class.getName());
}