
package com.envsync.eclipse.launch;

import org.eclipse.core.runtime.CoreException;
import org.eclipse.debug.core.ILaunchConfiguration;
import org.eclipse.jdt.launching.JavaLaunchDelegate;

import com.envsync.eclipse.listeners.LaunchConfigListener;

public class EnvSyncJavaLaunchDelegate extends JavaLaunchDelegate {

    private final LaunchConfigListener envSync =
            new LaunchConfigListener();

    @Override
    public String[] getEnvironment(
            ILaunchConfiguration configuration)
            throws CoreException {

        ILaunchConfiguration preparedConfiguration =
                envSync.prepareLaunchConfiguration(
                        configuration, null);

        return super.getEnvironment(preparedConfiguration);
    }
}
