
package com.envsync.eclipse.launch;

import java.util.Set;

import org.eclipse.core.runtime.CoreException;
import org.eclipse.core.runtime.IProgressMonitor;
import org.eclipse.core.runtime.IStatus;
import org.eclipse.core.runtime.Status;
import org.eclipse.debug.core.ILaunch;
import org.eclipse.debug.core.ILaunchConfiguration;
import org.eclipse.debug.core.ILaunchDelegate;
import org.eclipse.debug.core.model.ILaunchConfigurationDelegate;
import org.eclipse.debug.core.model.ILaunchConfigurationDelegate2;
import org.eclipse.debug.core.model.LaunchConfigurationDelegate;

import com.envsync.eclipse.Activator;
import com.envsync.eclipse.listeners.LaunchConfigListener;

public class EnvSyncSpringBootLaunchDelegate extends LaunchConfigurationDelegate {

	private static final String DELEGATE_ID = "com.envsync.eclipse.launch.springBoot";

	private final LaunchConfigListener envSync = new LaunchConfigListener();

	private ILaunchConfigurationDelegate getNativeDelegate(ILaunchConfiguration configuration, String mode)
			throws CoreException {

		ILaunchDelegate[] delegates = configuration.getType().getDelegates(Set.of(mode));

		for (ILaunchDelegate delegate : delegates) {

			if (DELEGATE_ID.equals(delegate.getId())) {
				continue;
			}

			ILaunchConfigurationDelegate candidate = delegate.getDelegate();

			if (candidate.getClass().getName().startsWith("org.springframework.")) {

				return candidate;
			}
		}

		throw new CoreException(
				new Status(IStatus.ERROR, Activator.PLUGIN_ID, "Native Spring Boot launch delegate not found."));
	}

	@Override
	public ILaunch getLaunch(ILaunchConfiguration configuration, String mode) throws CoreException {

		var delegate = getNativeDelegate(configuration, mode);

		if (delegate instanceof ILaunchConfigurationDelegate2 nativeDelegate) {

			return nativeDelegate.getLaunch(configuration, mode);
		}

		return super.getLaunch(configuration, mode);
	}

	@Override
	public boolean preLaunchCheck(ILaunchConfiguration configuration, String mode, IProgressMonitor monitor)
			throws CoreException {

		var delegate = getNativeDelegate(configuration, mode);

		if (delegate instanceof ILaunchConfigurationDelegate2 nativeDelegate) {

			return nativeDelegate.preLaunchCheck(configuration, mode, monitor);
		}

		return super.preLaunchCheck(configuration, mode, monitor);
	}

	@Override
	public boolean buildForLaunch(ILaunchConfiguration configuration, String mode, IProgressMonitor monitor)
			throws CoreException {

		var delegate = getNativeDelegate(configuration, mode);

		if (delegate instanceof ILaunchConfigurationDelegate2 nativeDelegate) {

			return nativeDelegate.buildForLaunch(configuration, mode, monitor);
		}

		return super.buildForLaunch(configuration, mode, monitor);
	}

	@Override
	public boolean finalLaunchCheck(ILaunchConfiguration configuration, String mode, IProgressMonitor monitor)
			throws CoreException {

		var delegate = getNativeDelegate(configuration, mode);

		if (delegate instanceof ILaunchConfigurationDelegate2 nativeDelegate) {

			return nativeDelegate.finalLaunchCheck(configuration, mode, monitor);
		}

		return super.finalLaunchCheck(configuration, mode, monitor);
	}

	@Override
	public void launch(ILaunchConfiguration configuration, String mode, ILaunch launch, IProgressMonitor monitor)
			throws CoreException {

		if (monitor != null && monitor.isCanceled()) {
			return;
		}

		ILaunchConfiguration preparedConfiguration = envSync.prepareLaunchConfiguration(configuration, monitor);

		if (monitor != null && monitor.isCanceled()) {
			return;
		}

		ILaunchConfigurationDelegate nativeDelegate = getNativeDelegate(configuration, mode);

		nativeDelegate.launch(preparedConfiguration, mode, launch, monitor);
	}
}
