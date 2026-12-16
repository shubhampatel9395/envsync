package com.envsync.eclipse.ui;

import org.eclipse.jface.viewers.LabelProvider;

import java.util.Map;

/**
 * Label provider for environment variable table entries.
 */
public class EnvLabelProvider extends LabelProvider {

    @Override
    public String getText(Object element) {
        if (element instanceof Map.Entry<?, ?> entry) {
            return entry.getKey() + " = " + entry.getValue();
        }
        return super.getText(element);
    }
}