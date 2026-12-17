package rspsi.gui;

import java.awt.Dimension;
import java.beans.IntrospectionException;
import java.beans.Introspector;
import java.beans.PropertyChangeEvent;

import javax.swing.JScrollPane;

import com.l2fprod.common.propertysheet.Property;
import com.l2fprod.common.propertysheet.PropertySheetPanel;

import client.IfType;
import rspsi.Editor;
import rspsi.IfTypeBean;
import rspsi.Interfaces;
import rspsi.Log;
import rspsi.Selected;

/**
 * The property sheet: the selected object's properties (see {@link IfTypeBean}), the ones its
 * type uses, editable in place. Hidden while several objects are selected.
 */
public class PropertyPanel extends JScrollPane {

    private final Workspace workspace;
    private PropertySheetPanel sheet;
    /** The interface the sheet shows; edits are written to it. */
    private IfType shown;

    public PropertyPanel(Workspace workspace) {
        this.workspace = workspace;
        setPreferredSize(new Dimension(265, 248));
        reset();
    }

    /** Empties the sheet. */
    public void reset() {
        sheet = new PropertySheetPanel();
        sheet.setPreferredSize(new Dimension(260, 245));
        sheet.addPropertySheetChangeListener(this::propertyChanged);
        shown = null;
        setViewportView(sheet);
    }

    /** The property sheet component. */
    public PropertySheetPanel getSheet() {
        return sheet;
    }

    /** Shows the selected object's properties. */
    public void update() {
        if (Editor.selection.size() > 1) {
            setVisible(false);
            return;
        }

        Selected selected = Editor.firstSelected();
        if ((selected == null) || (selected.component() == null)) {
            return;
        }

        try {
            IfType iface = selected.component();
            setVisible(true);
            sheet.setBeanInfo(Introspector.getBeanInfo(IfTypeBean.class));

            IfTypeBean bean = new IfTypeBean(iface);
            Property[] properties = sheet.getProperties();
            for (Property property : properties) {
                property.readFromObject(bean);
            }
            sheet.setProperties(properties);
            for (Property property : properties) {
                if (!IfTypeBean.isEditable(property.getName(), iface.type)) {
                    sheet.removeProperty(property);
                }
            }
            shown = iface;
        } catch (IntrospectionException | RuntimeException e) {
            Log.error("Could not show the properties of interface " + selected.component().id, e);
        }
    }

    /** Writes an edited property to the interface, keeping transparency and rotations in range. */
    private void propertyChanged(PropertyChangeEvent event) {
        Property property = (Property) event.getSource();
        if (shown == null) {
            return;
        }

        try {
            String name = property.getName();
            if (name.equals("transparency")) {
                clamp(property, -128, Integer.MAX_VALUE);
            }
            if (name.equals("modelPitch") || name.equals("modelYaw")) {
                clamp(property, 0, 2047);
            }

            synchronized (Interfaces.LOCK) {
                property.writeToObject(new IfTypeBean(shown));
            }
            workspace.updateInterfaces();
        } catch (RuntimeException e) {
            Log.error("Could not set " + property.getName() + " of interface " + shown.id, e);
        }
    }

    private static void clamp(Property property, int min, int max) {
        int value = Integer.parseInt(String.valueOf(property.getValue()));
        if (value < min) {
            property.setValue(min);
        } else if (value > max) {
            property.setValue(max);
        }
    }

}
