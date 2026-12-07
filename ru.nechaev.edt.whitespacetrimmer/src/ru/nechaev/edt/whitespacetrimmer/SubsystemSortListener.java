package ru.nechaev.edt.whitespacetrimmer;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.Set;

import org.eclipse.core.resources.IFile;
import org.eclipse.core.resources.IResource;
import org.eclipse.core.resources.IResourceChangeEvent;
import org.eclipse.core.resources.IResourceChangeListener;
import org.eclipse.core.resources.IResourceDelta;
import org.eclipse.core.resources.WorkspaceJob;
import org.eclipse.core.runtime.CoreException;
import org.eclipse.core.runtime.IProgressMonitor;
import org.eclipse.core.runtime.IStatus;
import org.eclipse.core.runtime.Status;
import org.eclipse.jface.preference.IPreferenceStore;
import org.eclipse.ui.IEditorInput;
import org.eclipse.ui.IEditorReference;
import org.eclipse.ui.IWorkbenchPage;
import org.eclipse.ui.IWorkbenchWindow;
import org.eclipse.ui.PartInitException;
import org.eclipse.ui.PlatformUI;

public final class SubsystemSortListener
    implements IResourceChangeListener
{

    @Override
    public void resourceChanged(IResourceChangeEvent event)
    {
        if (!store().getBoolean(PreferenceConstants.SORT_SUBSYSTEM_CONTENT))
        {
            return;
        }

        IResourceDelta delta = event.getDelta();
        if (delta == null)
        {
            return;
        }

        Set<IFile> changed = new LinkedHashSet<>();
        try
        {
            delta.accept(d -> {
                if (d.getKind() == IResourceDelta.CHANGED && (d.getFlags() & IResourceDelta.CONTENT) != 0
                    && d.getResource() instanceof IFile file && "mdo".equals(file.getFileExtension()))
                {
                    changed.add(file);
                }
                return true;
            });
        }
        catch (CoreException e)
        {
            return;
        }

        if (changed.isEmpty())
        {
            return;
        }

        WorkspaceJob job = new WorkspaceJob("Sort subsystem content")
        {
            @Override
            public IStatus runInWorkspace(IProgressMonitor monitor)
            {
                Set<IFile> open = openFiles();
                for (IFile file : changed)
                {
                    if (open.contains(file))
                    {
                        process(file, monitor);
                    }
                }
                return Status.OK_STATUS;
            }
        };
        job.schedule();
    }

    private static void process(IFile file, IProgressMonitor monitor)
    {
        try
        {
            if (!file.exists() || file.getLocation() == null)
            {
                return;
            }

            String path = file.getLocation().toString();
            String marker = store().getString(PreferenceConstants.PATH_MARKER);

            if (marker == null || marker.isBlank() || !path.contains(marker) || !path.contains("/Subsystems/"))
            {
                return;
            }

            String charset = file.getCharset();
            String text;
            try (InputStream in = file.getContents())
            {
                text = new String(in.readAllBytes(), charset);
            }

            String sorted = SubsystemContentSorter.sort(text);
            if (sorted == null)
            {
                return;
            }

            file.setContents(new ByteArrayInputStream(sorted.getBytes(charset)), IResource.KEEP_HISTORY, monitor);
        }
        catch (Exception e)
        {
            Activator.getDefault()
                .getLog()
                .log(new Status(IStatus.ERROR, Activator.PLUGIN_ID, "Subsystem content sorting failed: " + file, e));
        }
    }

    private static Set<IFile> openFiles()
    {
        Set<IFile> result = new HashSet<>();
        PlatformUI.getWorkbench().getDisplay().syncExec(() -> {
            for (IWorkbenchWindow w : PlatformUI.getWorkbench().getWorkbenchWindows())
            {
                for (IWorkbenchPage p : w.getPages())
                {
                    for (IEditorReference r : p.getEditorReferences())
                    {
                        try
                        {
                            IEditorInput in = r.getEditorInput();
                            IFile f = in.getAdapter(IFile.class);
                            if (f != null)
                            {
                                result.add(f);
                            }
                        }
                        catch (PartInitException ignored)
                        {
                            // пропускаем недоступный редактор
                        }
                    }
                }
            }
        });
        return result;
    }

    private static IPreferenceStore store()
    {
        return Activator.getDefault().getPreferenceStore();
    }
}
