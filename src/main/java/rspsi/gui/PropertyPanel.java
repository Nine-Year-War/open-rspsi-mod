package rspsi.gui;

import java.awt.BorderLayout;
import java.beans.PropertyChangeEvent;
import java.util.Comparator;
import java.util.List;

import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;

import com.l2fprod.common.propertysheet.Property;
import com.l2fprod.common.propertysheet.PropertyRendererRegistry;
import com.l2fprod.common.propertysheet.PropertySheet;
import com.l2fprod.common.propertysheet.PropertySheetPanel;
import com.l2fprod.common.swing.renderer.DefaultCellRenderer;

import rspsi.Editor;
import rspsi.History;
import rspsi.IfTypeBean;
import rspsi.Interfaces;
import rspsi.Log;
import rspsi.Selected;

/**
 * The Inspector's Properties tab: the selected object's properties (see {@link IfTypeBean}), the
 * ones its type uses, in sections (General, Transform, Appearance, Behaviour), editable in place.
 * Every edit is one undoable step.
 */
public class PropertyPanel extends JPanel {

    private final Workspace workspace;
    private final JLabel heading = new JLabel(" ", SwingConstants.LEFT);
    private final JLabel several = new JLabel("Several objects selected", SwingConstants.CENTER);
    private final PropertySheetPanel sheet = new PropertySheetPanel();

    /** The object the sheet shows; edits are written to it. */
    private Selected shown;
    /**
     * True while the sheet is being filled with an object's values. Filling it fires change
     * events, which must not be written back: they are not edits.
     */
    private boolean loading;

    public PropertyPanel(Workspace workspace) {
        super(new BorderLayout());
        this.workspace = workspace;

        List<String> sections = IfTypeBean.sections();
        sheet.setMode(PropertySheet.VIEW_AS_CATEGORIES);
        sheet.setSortingCategories(true);
        sheet.setCategorySortingComparator(Comparator.comparingInt(category -> sections.indexOf(String.valueOf(category))));
        sheet.setSortingProperties(false);
        sheet.setDescriptionVisible(false);
        sheet.setToolBarVisible(false);
        sheet.addPropertySheetChangeListener(this::propertyChanged);
        // IDs and coordinates read better as 5296 than 5,296.
        DefaultCellRenderer plainNumbers = new DefaultCellRenderer() {
            @Override
            protected String convertToString(Object value) {
                return String.valueOf(value);
            }
        };
        PropertyRendererRegistry renderers = new PropertyRendererRegistry();
        renderers.registerDefaults();
        renderers.registerRenderer(int.class, plainNumbers);
        renderers.registerRenderer(Integer.class, plainNumbers);
        sheet.setRendererFactory(renderers);

        heading.setBorder(javax.swing.BorderFactory.createEmptyBorder(4, 6, 4, 6));
        add(heading, BorderLayout.NORTH);
        add(sheet, BorderLayout.CENTER);
    }

    /** The property sheet component. */
    public PropertySheetPanel getSheet() {
        return sheet;
    }

    /** Empties the sheet. */
    public void reset() {
        stopEditing();
        loading = true;
        try {
            sheet.setProperties(new Property[0]);
        } finally {
            loading = false;
        }
        shown = null;
        heading.setText(" ");
    }

    /** Shows the selected object's properties (or a note, if several are selected). */
    public void update() {
        stopEditing();

        List<Selected> selection = Editor.selection();
        if (selection.size() > 1) {
            showSeveral(true);
            shown = null;
            heading.setText(selection.size() + " objects selected");
            return;
        }
        showSeveral(false);

        Selected selected = Editor.firstSelected();
        if ((selected == null) || (selected.component() == null)) {
            reset();
            return;
        }

        loading = true;
        try {
            shown = selected;
            sheet.setProperties(IfTypeBean.descriptors(selected.component().type, !selected.isWhole()));
            sheet.readFromObject(IfTypeBean.of(selected));
            heading.setText(describe(selected));
        } catch (RuntimeException e) {
            Log.error("Could not show the properties of interface " + selected.component().id, e);
        } finally {
            loading = false;
        }
    }

    /** "Sprite 5296 (layer 3 of 5292)", or "Container 5292". */
    private static String describe(Selected selected) {
        String text = IfTypeBean.typeName(selected.component().type) + " " + selected.component().id;
        return selected.isWhole() ? text : text + "  (layer " + selected.layer() + " of " + selected.parent().id + ")";
    }

    private void showSeveral(boolean several) {
        if (several == (this.several.getParent() == this)) {
            return;
        }
        remove(several ? sheet : this.several);
        add(several ? this.several : sheet, BorderLayout.CENTER);
        revalidate();
        repaint();
    }

    /** Writes a value still being typed to the object shown now, before the sheet changes. */
    private void stopEditing() {
        if (sheet.getTable().isEditing()) {
            sheet.getTable().getCellEditor().stopCellEditing();
        }
    }

    /** Writes an edited property to the object, as one undoable step, keeping values in range. */
    private void propertyChanged(PropertyChangeEvent event) {
        Property property = (Property) event.getSource();
        Selected target = shown;
        if (loading || (target == null)) {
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
            // What the interface format can store (see Interfaces.position and size).
            if (name.equals("x") || name.equals("y")) {
                clamp(property, Interfaces.MIN_POSITION, Interfaces.MAX_POSITION);
            }
            if (name.equals("width") || name.equals("height") || name.equals("scrollableHeight")
                || name.equals("contentType") || name.equals("modelZoom")) {
                clamp(property, 0, Interfaces.MAX_SIZE);
            }

            IfTypeBean bean = IfTypeBean.of(target);
            History.record("Set " + name, bean.affectedIds(), () -> {
                synchronized (Interfaces.LOCK) {
                    property.writeToObject(bean);
                }
            });
            workspace.updateInterfaces();
            if (name.equals("type") || name.equals("x") || name.equals("y")) {
                workspace.hierarchy.update(); // the tree shows types and positions
            }
            if (name.equals("type")) {
                // Another type has other properties: show its own (once the sheet has finished this event).
                SwingUtilities.invokeLater(this::update);
            }
        } catch (RuntimeException e) {
            Log.error("Could not set " + property.getName() + " of interface " + target.component().id, e);
        }
    }

    /** Brings a number property into range, without that adjustment counting as another edit. */
    private void clamp(Property property, int min, int max) {
        int value = Integer.parseInt(String.valueOf(property.getValue()));
        int clamped = Math.clamp(value, min, max);
        if (clamped != value) {
            loading = true;
            try {
                property.setValue(clamped);
            } finally {
                loading = false;
            }
        }
    }

}
