package com.molview.app.model;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * Editable chemical drawing document. A single, insertion-ordered object list
 * keeps z-order stable while typed accessors expose atoms, bonds and annotations.
 *
 * <p>Typed views and the id/adjacency indexes are maintained incrementally by
 * {@link #add}, {@link #remove}, {@link #removeAll} and {@link #clear}, so the
 * accessors do not rescan and reallocate the whole object list on every call.
 * This matters because the renderer and the editor query them many times per
 * frame and per edit.</p>
 */
public final class ChemDocument {
    private final List<ChemObject> objects = new ArrayList<>();
    private final List<Atom> atoms = new ArrayList<>();
    private final List<Bond> bonds = new ArrayList<>();
    private final List<Annotation> annotations = new ArrayList<>();
    private final List<ChargeMark> chargeMarks = new ArrayList<>();
    private final List<ElectronMark> electronMarks = new ArrayList<>();
    private final List<Arrow> arrows = new ArrayList<>();
    private final List<Bracket> brackets = new ArrayList<>();
    private final List<TextLabel> textLabels = new ArrayList<>();

    private final Map<String, ChemObject> objectsById = new HashMap<>();
    /** Incident bonds per atom, in document insertion order. */
    private final Map<Atom, List<Bond>> bondsByAtom = new HashMap<>();

    private final List<ChemObject> objectsView = Collections.unmodifiableList(objects);
    private final List<Atom> atomsView = Collections.unmodifiableList(atoms);
    private final List<Bond> bondsView = Collections.unmodifiableList(bonds);
    private final List<Annotation> annotationsView = Collections.unmodifiableList(annotations);
    private final List<ChargeMark> chargeMarksView = Collections.unmodifiableList(chargeMarks);
    private final List<ElectronMark> electronMarksView = Collections.unmodifiableList(electronMarks);
    private final List<Arrow> arrowsView = Collections.unmodifiableList(arrows);
    private final List<Bracket> bracketsView = Collections.unmodifiableList(brackets);
    private final List<TextLabel> textLabelsView = Collections.unmodifiableList(textLabels);

    private String title = "Untitled";

    public ChemDocument() {
    }

    public ChemDocument(String title) {
        this.title = title == null || title.isBlank() ? "Untitled" : title;
    }

    public String getTitle() {
        return title;
    }

    public void setTitle(String title) {
        this.title = title == null || title.isBlank() ? "Untitled" : title;
    }

    public List<ChemObject> objects() {
        return objectsView;
    }

    public List<Atom> atoms() {
        return atomsView;
    }

    public List<Bond> bonds() {
        return bondsView;
    }

    public List<Annotation> annotations() {
        return annotationsView;
    }

    public List<ChargeMark> chargeMarks() {
        return chargeMarksView;
    }

    public List<ElectronMark> electronMarks() {
        return electronMarksView;
    }

    public List<Arrow> arrows() {
        return arrowsView;
    }

    public List<Bracket> brackets() {
        return bracketsView;
    }

    public List<TextLabel> textLabels() {
        return textLabelsView;
    }

    public void add(ChemObject object) {
        Objects.requireNonNull(object);
        if (objectsById.containsKey(object.getId())) {
            throw new IllegalArgumentException("Duplicate object id: " + object.getId());
        }
        objects.add(object);
        objectsById.put(object.getId(), object);
        if (object instanceof Atom atom) {
            atoms.add(atom);
        } else if (object instanceof Bond bond) {
            bonds.add(bond);
            indexBond(bond);
        } else if (object instanceof ChargeMark charge) {
            chargeMarks.add(charge);
            annotations.add(charge);
        } else if (object instanceof ElectronMark mark) {
            electronMarks.add(mark);
            annotations.add(mark);
        } else if (object instanceof TextLabel label) {
            textLabels.add(label);
            annotations.add(label);
        } else if (object instanceof Annotation annotation) {
            annotations.add(annotation);
        } else if (object instanceof Arrow arrow) {
            arrows.add(arrow);
        } else if (object instanceof Bracket bracket) {
            brackets.add(bracket);
        }
    }

    public void addAll(Collection<? extends ChemObject> toAdd) {
        for (ChemObject object : toAdd) {
            add(object);
        }
    }

    /**
     * Removes a single object from the document and its typed/id indexes.
     * Bonds that refer to a removed atom are deliberately left in place, exactly
     * as before this index existed; use {@link #removeAll} for the cascading
     * deletion the editor performs.
     */
    public boolean remove(ChemObject object) {
        if (object == null || !objects.remove(object)) {
            return false;
        }
        objectsById.remove(object.getId());
        if (object instanceof Atom atom) {
            atoms.remove(atom);
        } else if (object instanceof Bond bond) {
            bonds.remove(bond);
            unindexBond(bond);
        } else if (object instanceof ChargeMark charge) {
            chargeMarks.remove(charge);
            annotations.remove(charge);
        } else if (object instanceof ElectronMark mark) {
            electronMarks.remove(mark);
            annotations.remove(mark);
        } else if (object instanceof TextLabel label) {
            textLabels.remove(label);
            annotations.remove(label);
        } else if (object instanceof Annotation annotation) {
            annotations.remove(annotation);
        } else if (object instanceof Arrow arrow) {
            arrows.remove(arrow);
        } else if (object instanceof Bracket bracket) {
            brackets.remove(bracket);
        }
        return true;
    }

    public void removeAll(Collection<? extends ChemObject> toRemove) {
        if (toRemove.isEmpty()) {
            return;
        }
        Set<ChemObject> expanded = new HashSet<>(toRemove);
        Set<Atom> removedAtoms = new HashSet<>();
        for (ChemObject object : toRemove) {
            if (object instanceof Atom atom) {
                removedAtoms.add(atom);
            }
        }
        if (!removedAtoms.isEmpty()) {
            for (Atom atom : removedAtoms) {
                List<Bond> incident = bondsByAtom.get(atom);
                if (incident != null) {
                    expanded.addAll(incident);
                }
            }
            Set<String> removedIds = new HashSet<>();
            for (Atom atom : removedAtoms) {
                removedIds.add(atom.getId());
            }
            for (Annotation annotation : annotations) {
                if (annotation.getAttachedAtomId() != null
                        && removedIds.contains(annotation.getAttachedAtomId())) {
                    expanded.add(annotation);
                }
            }
        }
        for (ChemObject object : expanded) {
            remove(object);
        }
    }

    public void clear() {
        objects.clear();
        atoms.clear();
        bonds.clear();
        annotations.clear();
        chargeMarks.clear();
        electronMarks.clear();
        arrows.clear();
        brackets.clear();
        textLabels.clear();
        objectsById.clear();
        bondsByAtom.clear();
    }

    public boolean isEmpty() {
        return objects.isEmpty();
    }

    public boolean contains(ChemObject object) {
        return object != null && objectsById.get(object.getId()) == object;
    }

    public ChemObject findById(String id) {
        if (id == null) {
            return null;
        }
        return objectsById.get(id);
    }

    /**
     * Note: object ids must be stable while an object is in a document. The id
     * index is built on insertion, so changing {@link ChemObject#setId} after
     * {@link #add} would make {@code findById}/{@code contains} stale.
     */

    public Atom findAtom(String id) {
        ChemObject object = findById(id);
        return object instanceof Atom atom ? atom : null;
    }

    /**
     * Incident bonds of an atom. The returned view is backed by the document and
     * carries no per-call scan or copy.
     */
    public List<Bond> bondsOf(Atom atom) {
        if (atom == null) {
            return List.of();
        }
        List<Bond> incident = bondsByAtom.get(atom);
        return incident == null ? List.of() : Collections.unmodifiableList(incident);
    }

    public int bondCount(Atom atom) {
        if (atom == null) {
            return 0;
        }
        List<Bond> incident = bondsByAtom.get(atom);
        return incident == null ? 0 : incident.size();
    }

    public List<Annotation> annotationsOf(Atom atom) {
        if (atom == null) {
            return List.of();
        }
        List<Annotation> result = new ArrayList<>();
        String id = atom.getId();
        for (Annotation annotation : annotations) {
            if (id.equals(annotation.getAttachedAtomId())) {
                result.add(annotation);
            }
        }
        return result;
    }

    public int formalCharge(Atom atom) {
        if (atom == null) {
            return 0;
        }
        int charge = 0;
        String id = atom.getId();
        for (ChargeMark mark : chargeMarks) {
            if (id.equals(mark.getAttachedAtomId()) && !mark.getKind().isPartial()) {
                charge += mark.getKind().formalCharge();
            }
        }
        return charge;
    }

    public Bounds bounds() {
        Bounds result = null;
        for (ChemObject object : objects) {
            Bounds b = object.bounds();
            result = result == null ? b : result.union(b);
        }
        return result;
    }

    public Bounds selectionBounds() {
        Bounds result = null;
        for (ChemObject object : objects) {
            if (object.isSelected()) {
                Bounds b = object.bounds();
                result = result == null ? b : result.union(b);
            }
        }
        return result;
    }

    public List<ChemObject> selectedObjects() {
        List<ChemObject> result = new ArrayList<>();
        for (ChemObject object : objects) {
            if (object.isSelected()) {
                result.add(object);
            }
        }
        return result;
    }

    /** Number of selected objects without allocating a selection list. */
    public int selectedCount() {
        int count = 0;
        for (ChemObject object : objects) {
            if (object.isSelected()) {
                count++;
            }
        }
        return count;
    }

    public void clearSelection() {
        for (ChemObject object : objects) {
            object.setSelected(false);
        }
    }

    public void selectAll() {
        for (ChemObject object : objects) {
            object.setSelected(true);
        }
    }

    public void selectOnly(ChemObject object) {
        clearSelection();
        if (object != null) {
            object.setSelected(true);
        }
    }

    public void toggleSelection(ChemObject object) {
        if (object != null) {
            object.setSelected(!object.isSelected());
        }
    }

    /** Selects a whole connected molecular structure, including attached marks. */
    public Set<ChemObject> structureFor(ChemObject seed) {
        Set<ChemObject> result = new LinkedHashSet<>();
        if (seed == null) {
            return result;
        }
        Deque<Atom> queue = new ArrayDeque<>();
        Set<Atom> seen = new HashSet<>();
        if (seed instanceof Atom atom) {
            queue.add(atom);
        } else if (seed instanceof Bond bond) {
            queue.add(bond.getFrom());
            queue.add(bond.getTo());
        }
        while (!queue.isEmpty()) {
            Atom atom = queue.removeFirst();
            if (!seen.add(atom)) {
                continue;
            }
            result.add(atom);
            for (Bond bond : bondsOf(atom)) {
                result.add(bond);
                Atom other = bond.other(atom);
                if (!seen.contains(other)) {
                    queue.addLast(other);
                }
            }
        }
        Set<String> atomIds = new HashSet<>();
        for (Atom atom : seen) {
            atomIds.add(atom.getId());
        }
        for (Annotation annotation : annotations) {
            if (annotation.getAttachedAtomId() != null
                    && atomIds.contains(annotation.getAttachedAtomId())) {
                result.add(annotation);
            }
        }
        if (seed instanceof Annotation annotation) {
            result.add(annotation);
        }
        return result;
    }

    public void selectStructure(ChemObject seed) {
        Set<ChemObject> structure = structureFor(seed);
        clearSelection();
        for (ChemObject object : structure) {
            object.setSelected(true);
        }
    }

    /**
     * Builds a detached document from selected objects. Bonds between selected
     * atoms are included automatically; selected bond endpoints are included so
     * copy/paste never creates dangling bonds.
     */
    public ChemDocument extractFragment(Collection<? extends ChemObject> selected, boolean preserveIds) {
        ChemDocument fragment = new ChemDocument("Fragment");
        Set<Atom> sourceAtoms = new LinkedHashSet<>();
        for (ChemObject object : selected) {
            if (object instanceof Atom atom) {
                sourceAtoms.add(atom);
            } else if (object instanceof Bond bond) {
                sourceAtoms.add(bond.getFrom());
                sourceAtoms.add(bond.getTo());
            }
        }
        Map<Atom, Atom> atomMap = new HashMap<>();
        Map<String, String> idMap = new HashMap<>();
        for (Atom atom : sourceAtoms) {
            Atom copy = atom.copy(preserveIds);
            atomMap.put(atom, copy);
            idMap.put(atom.getId(), copy.getId());
            copy.setSelected(true);
            fragment.add(copy);
        }
        for (Bond bond : bonds) {
            boolean endpointsCopied = atomMap.containsKey(bond.getFrom()) && atomMap.containsKey(bond.getTo());
            if (endpointsCopied && (selected.contains(bond) || sourceAtoms.contains(bond.getFrom())
                    || sourceAtoms.contains(bond.getTo()))) {
                Bond copy = bond.copy(atomMap, preserveIds);
                copy.setSelected(true);
                fragment.add(copy);
            }
        }
        Set<String> copiedAtomIds = new HashSet<>();
        for (Atom atom : sourceAtoms) {
            copiedAtomIds.add(atom.getId());
        }
        for (Annotation annotation : annotations) {
            boolean attachedToCopied = annotation.getAttachedAtomId() != null
                    && copiedAtomIds.contains(annotation.getAttachedAtomId());
            if (selected.contains(annotation) || attachedToCopied) {
                if (annotation.getAttachedAtomId() != null
                        && !copiedAtomIds.contains(annotation.getAttachedAtomId())) {
                    continue;
                }
                Annotation copy = (Annotation) annotation.copy(preserveIds);
                if (copy.getAttachedAtomId() != null) {
                    copy.setAttachedAtomId(idMap.get(copy.getAttachedAtomId()));
                }
                copy.setSelected(true);
                fragment.add(copy);
            }
        }
        for (ChemObject object : objects) {
            if ((object instanceof Arrow || object instanceof Bracket)
                    && selected.contains(object)) {
                ChemObject copy = object.copy(preserveIds);
                copy.setSelected(true);
                fragment.add(copy);
            }
        }
        return fragment;
    }

    public ChemDocument deepCopy() {
        ChemDocument copy = new ChemDocument(title);
        Map<Atom, Atom> atomMap = new HashMap<>();
        for (Atom atom : atoms) {
            Atom atomCopy = atom.copy(true);
            atomMap.put(atom, atomCopy);
            copy.add(atomCopy);
        }
        for (Bond bond : bonds) {
            copy.add(bond.copy(atomMap, true));
        }
        for (Annotation annotation : annotations) {
            copy.add((Annotation) annotation.copy(true));
        }
        for (ChemObject object : objects) {
            if (object instanceof Arrow || object instanceof Bracket) {
                copy.add(object.copy(true));
            }
        }
        return copy;
    }

    /** Returns connected components as atom lists, in document order. */
    public List<List<Atom>> components() {
        List<List<Atom>> components = new ArrayList<>();
        Set<Atom> visited = new HashSet<>();
        for (Atom atom : atoms) {
            if (visited.contains(atom)) {
                continue;
            }
            List<Atom> component = new ArrayList<>();
            Deque<Atom> queue = new ArrayDeque<>();
            queue.add(atom);
            while (!queue.isEmpty()) {
                Atom current = queue.removeFirst();
                if (!visited.add(current)) {
                    continue;
                }
                component.add(current);
                for (Bond bond : bondsOf(current)) {
                    Atom other = bond.other(current);
                    if (!visited.contains(other)) {
                        queue.addLast(other);
                    }
                }
            }
            components.add(component);
        }
        return components;
    }

    public void translateSelected(double dx, double dy) {
        Set<Atom> atomsToMove = new LinkedHashSet<>();
        Set<ChemObject> direct = new LinkedHashSet<>();
        for (ChemObject object : selectedObjects()) {
            if (object instanceof Atom atom) {
                atomsToMove.add(atom);
                direct.add(atom);
            } else if (object instanceof Bond bond) {
                atomsToMove.add(bond.getFrom());
                atomsToMove.add(bond.getTo());
            } else {
                direct.add(object);
            }
        }
        Set<String> movedAtomIds = new HashSet<>();
        for (Atom atom : atomsToMove) {
            movedAtomIds.add(atom.getId());
        }
        for (ChemObject object : objects) {
            if (object instanceof Annotation annotation
                    && annotation.getAttachedAtomId() != null
                    && movedAtomIds.contains(annotation.getAttachedAtomId())
                    && !direct.contains(annotation)) {
                direct.add(annotation);
            }
        }
        for (ChemObject object : direct) {
            if (object instanceof Bond) {
                continue;
            }
            object.translate(dx, dy);
        }
        for (Atom atom : atomsToMove) {
            atom.translate(dx, dy);
        }
    }

    public void rotateSelected(double angleRadians) {
        Bounds bounds = selectionBounds();
        if (bounds == null) {
            return;
        }
        rotateSelectedAround(angleRadians, bounds.centerX(), bounds.centerY());
    }

    /** Rotates the selection around an explicit pivot. */
    public void rotateSelectedAround(double angleRadians, double cx, double cy) {
        double cos = Math.cos(angleRadians);
        double sin = Math.sin(angleRadians);
        Set<ChemObject> direct = new LinkedHashSet<>();
        Set<Atom> atomsToRotate = new LinkedHashSet<>();
        for (ChemObject object : selectedObjects()) {
            if (object instanceof Atom atom) {
                atomsToRotate.add(atom);
            } else if (object instanceof Bond bond) {
                atomsToRotate.add(bond.getFrom());
                atomsToRotate.add(bond.getTo());
            } else {
                direct.add(object);
            }
        }
        Set<String> movedAtomIds = new HashSet<>();
        for (Atom atom : atomsToRotate) {
            movedAtomIds.add(atom.getId());
        }
        for (Annotation annotation : annotations) {
            if (annotation.getAttachedAtomId() != null
                    && movedAtomIds.contains(annotation.getAttachedAtomId())) {
                direct.add(annotation);
            }
        }
        for (Atom atom : atomsToRotate) {
            double dx = atom.getX() - cx;
            double dy = atom.getY() - cy;
            atom.setPosition(cx + dx * cos - dy * sin, cy + dx * sin + dy * cos);
        }
        for (ChemObject object : direct) {
            if (object instanceof ChargeMark charge) {
                double dx = charge.getX() - cx;
                double dy = charge.getY() - cy;
                charge.setPosition(cx + dx * cos - dy * sin, cy + dx * sin + dy * cos);
            } else if (object instanceof ElectronMark electron) {
                double dx = electron.getX() - cx;
                double dy = electron.getY() - cy;
                electron.setPosition(cx + dx * cos - dy * sin, cy + dx * sin + dy * cos);
            } else if (object instanceof TextLabel label) {
                double dx = label.getX() - cx;
                double dy = label.getY() - cy;
                label.setPosition(cx + dx * cos - dy * sin, cy + dx * sin + dy * cos);
            } else if (object instanceof Arrow arrow) {
                double x1 = arrow.getX1() - cx;
                double y1 = arrow.getY1() - cy;
                double xc = arrow.getControlX() - cx;
                double yc = arrow.getControlY() - cy;
                double x2 = arrow.getX2() - cx;
                double y2 = arrow.getY2() - cy;
                arrow.setPoints(
                        cx + x1 * cos - y1 * sin, cy + x1 * sin + y1 * cos,
                        cx + xc * cos - yc * sin, cy + xc * sin + yc * cos,
                        cx + x2 * cos - y2 * sin, cy + x2 * sin + y2 * cos);
            } else if (object instanceof Bracket bracket) {
                double dx = bracket.getX() + bracket.getWidth() / 2 - cx;
                double dy = bracket.getY() + bracket.getHeight() / 2 - cy;
                double nx = cx + dx * cos - dy * sin;
                double ny = cy + dx * sin + dy * cos;
                bracket.setFrame(nx - bracket.getWidth() / 2, ny - bracket.getHeight() / 2,
                        bracket.getWidth(), bracket.getHeight());
            }
        }
    }

    /**
     * Moves an object to the end of the z-order. The object stays in the same
     * typed view, which also moves it to the end of that type's draw order.
     */
    public void moveToFront(ChemObject object) {
        if (object == null || !objects.remove(object)) {
            return;
        }
        objects.add(object);
        moveToEndOfTypedView(object);
    }

    public Map<String, Atom> atomByIdMap() {
        Map<String, Atom> map = new HashMap<>();
        for (Atom atom : atoms) {
            map.put(atom.getId(), atom);
        }
        return map;
    }

    private void indexBond(Bond bond) {
        addIncident(bond.getFrom(), bond);
        addIncident(bond.getTo(), bond);
    }

    private void unindexBond(Bond bond) {
        removeIncident(bond.getFrom(), bond);
        removeIncident(bond.getTo(), bond);
    }

    private void addIncident(Atom atom, Bond bond) {
        bondsByAtom.computeIfAbsent(atom, ignored -> new ArrayList<>(3)).add(bond);
    }

    private void removeIncident(Atom atom, Bond bond) {
        List<Bond> incident = bondsByAtom.get(atom);
        if (incident == null) {
            return;
        }
        incident.remove(bond);
        if (incident.isEmpty()) {
            bondsByAtom.remove(atom);
        }
    }

    private void moveToEndOfTypedView(ChemObject object) {
        if (object instanceof Atom atom) {
            moveToEnd(atoms, atom);
        } else if (object instanceof Bond bond) {
            moveToEnd(bonds, bond);
            moveToEndIncident(bond.getFrom(), bond);
            moveToEndIncident(bond.getTo(), bond);
        } else if (object instanceof ChargeMark charge) {
            moveToEnd(chargeMarks, charge);
            moveToEnd(annotations, charge);
        } else if (object instanceof ElectronMark mark) {
            moveToEnd(electronMarks, mark);
            moveToEnd(annotations, mark);
        } else if (object instanceof TextLabel label) {
            moveToEnd(textLabels, label);
            moveToEnd(annotations, label);
        } else if (object instanceof Annotation annotation) {
            moveToEnd(annotations, annotation);
        } else if (object instanceof Arrow arrow) {
            moveToEnd(arrows, arrow);
        } else if (object instanceof Bracket bracket) {
            moveToEnd(brackets, bracket);
        }
    }

    private static <T> void moveToEnd(List<T> list, T element) {
        if (list.remove(element)) {
            list.add(element);
        }
    }

    private void moveToEndIncident(Atom atom, Bond bond) {
        List<Bond> incident = bondsByAtom.get(atom);
        if (incident != null) {
            moveToEnd(incident, bond);
        }
    }
}
