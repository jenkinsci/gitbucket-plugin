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
