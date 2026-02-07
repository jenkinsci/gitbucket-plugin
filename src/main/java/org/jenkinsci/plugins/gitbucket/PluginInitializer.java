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

import hudson.init.InitMilestone;
import hudson.init.Initializer;
import jenkins.model.Jenkins;

public class PluginInitializer {
    
    @Initializer(after = InitMilestone.PLUGINS_STARTED)
    public static void registerExtensions() {
        // Force registration of the trigger descriptor
        try {
            Jenkins jenkins = Jenkins.get();
            hudson.triggers.TriggerDescriptor descriptor = new GitBucketPushTrigger.DescriptorImpl();
            jenkins.getExtensionList(hudson.triggers.TriggerDescriptor.class).add(descriptor);
        } catch (Exception e) {
            java.util.logging.Logger.getLogger(PluginInitializer.class.getName())
                .severe("Failed to register GitBucketPushTrigger: " + e.getMessage());
        }
    }
}