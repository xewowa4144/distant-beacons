package com.xewowa4144.distantbeacons;

import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

public final class BeaconManagerScreen extends Screen {
    private final Screen parent;
    private EditBox formNameBox, xBox, yBox, zBox, dimensionBox, searchBox, nameSearchBox;

    private int selectedColor = 0xFFFFFF;

    private String savedFormName = "", savedX = "", savedY = "", savedZ = "";
    private String savedDimension = "", savedSearch = "", savedNameSearch = "";

    private String typeFilter = "ALL";
    private String statusFilter = "ALL";
    private String sortAxis = "X";
    private String dimensionFilter = "ALL";

    private boolean searchMode = false;
    private boolean nameSearchMode = false;
    private boolean sortDescending = false;

    private int searchToggleX, searchToggleY;
    private int nameToggleX, nameToggleY;
    private int scrollOffset = 0;

    private int listTop, listBottom, listLeft, listWidth, tableWidth;
    private static final int NAME_WIDTH = 116;

    // Responsive layout, recalculated in init() for the current GUI size.
    // compactWidth: two-line rows for narrow screens. compactHeight: the add form is collapsed.
    private boolean compactWidth, compactHeight, showAddForm, formVisible, showSubtitle;
    private int formLeft, formW, formY, titleY;
    private int rowHeight, lineDY, scrollTrackX;
    private int nameX, nameW, dimX, dimW, coordX, coordW;
    private int typeX, typeW, statusX, statusW, colorX, colorW, deleteX, deleteW;
    private int visibleRows, totalEntries;

    public BeaconManagerScreen(Screen parent) {
        super(Component.literal("Distant Beacons Manager"));
        this.parent = parent;
        // Start from the view used last time.
        this.dimensionFilter = DistantBeaconsConfig.managerDimension;
        this.typeFilter = DistantBeaconsConfig.managerType;
        this.statusFilter = DistantBeaconsConfig.managerStatus;
        this.sortAxis = DistantBeaconsConfig.managerSortAxis;
        this.sortDescending = DistantBeaconsConfig.managerSortDescending;
    }

    // Storage version this screen's buttons were built from; a change means the list is stale.
    private int seenStorageVersion = -1;

    private int verifyTicks;

    @Override
    public void tick() {
        super.tick();
        // Re-check the loaded part of the world twice a second while the menu is open.
        if (++verifyTicks % 10 == 0) {
            ClientBeaconStorage.verifyLoadedBeacons();
        }
        int current = ClientBeaconStorage.version();
        if (current != seenStorageVersion) {
            rebuild();
        }
    }

    @Override
    protected void init() {
        ClientBeaconStorage.verifyLoadedBeacons();
        seenStorageVersion = ClientBeaconStorage.version();

        int center = width / 2;
        compactWidth = width < 700;
        compactHeight = height < 260;

        // ---- Add-beam form -------------------------------------------------
        // On short screens the form is collapsed behind a toggle so the list keeps its room.
        formW = Math.min(440, width - 24);
        formLeft = center - formW / 2;
        int top;

        if (compactHeight) {
            titleY = 6;
            showSubtitle = false;
            formY = 42;
            formVisible = showAddForm;

            addRenderableWidget(Button.builder(
                    Component.literal(showAddForm ? "[-] Add beam" : "[+] Add beam"),
                    b -> {
                        showAddForm = !showAddForm;
                        rebuild();
                    })
                .bounds(formLeft, 18, formW, 20)
                .build());

            top = showAddForm ? formY + 80 : 42;
        } else {
            titleY = 18;
            showSubtitle = true;
            formY = 58;
            formVisible = true;
            top = formY + 80;
        }

        if (formVisible) {
            // Name, X, Y, Z and dimension share the row width, so it fits at every GUI scale.
            int[] fw = split(formW, 4, 6, 5, 5, 5, 9);
            int fx = formLeft;
            formNameBox = field(fx, formY, fw[0], "Name");
            formNameBox.setMaxLength(ClientBeaconStorage.MAX_NAME_LENGTH);
            fx += fw[0] + 4;
            xBox = field(fx, formY, fw[1], "X");
            fx += fw[1] + 4;
            yBox = field(fx, formY, fw[2], "Y");
            fx += fw[2] + 4;
            zBox = field(fx, formY, fw[3], "Z");
            fx += fw[3] + 4;
            dimensionBox = field(fx, formY, fw[4], "Dimension id");

            formNameBox.setValue(savedFormName);
            xBox.setValue(savedX);
            yBox.setValue(savedY);
            zBox.setValue(savedZ);
            dimensionBox.setValue(savedDimension);

            addRenderableWidget(formNameBox);
            addRenderableWidget(xBox);
            addRenderableWidget(yBox);
            addRenderableWidget(zBox);
            addRenderableWidget(dimensionBox);

            addRenderableWidget(Button.builder(
                    Component.literal("Beam color: " + hex(selectedColor)),
                    b -> openPicker(null))
                .bounds(formLeft, formY + 26, formW - 28, 20)
                .build());

            addRenderableWidget(Button.builder(Component.literal(""), b -> openPicker(null))
                .bounds(formLeft + formW - 24, formY + 26, 24, 20)
                .build());

            addRenderableWidget(Button.builder(Component.literal("Add beam"), b -> addBeam())
                .bounds(formLeft, formY + 50, formW, 20)
                .build());
        } else {
            formNameBox = null;
            xBox = null;
            yBox = null;
            zBox = null;
            dimensionBox = null;
        }

        // ---- Table geometry ------------------------------------------------
        int backY = compactHeight ? height - 26 : height - 28;
        listTop = top;
        listBottom = compactHeight ? backY - 6 : height - 36;
        int headerHeight;

        if (compactWidth) {
            // Narrow screens (GUI scale 3 or 4): the same single row per beacon with tighter
            // columns. Labels shorten themselves when a button gets too narrow (see fit()).
            int cw = Math.min(width - 8, 620);
            tableWidth = cw;
            listLeft = center - cw / 2;
            scrollTrackX = listLeft + cw - 5;
            int usable = cw - 9;

            int[] cols = split(usable, 3, 7, 6, 9, 3, 5, 4, 4);
            nameX = listLeft;
            nameW = cols[0];
            dimX = nameX + nameW + 3;
            dimW = cols[1];
            coordX = dimX + dimW + 3;
            coordW = cols[2];
            typeX = coordX + coordW + 3;
            typeW = cols[3];
            statusX = typeX + typeW + 3;
            statusW = cols[4];
            colorX = statusX + statusW + 3;
            colorW = cols[5];
            deleteX = colorX + colorW + 3;
            deleteW = cols[6];

            lineDY = 0;
            rowHeight = 24;
            headerHeight = 24;
        } else {
            listWidth = Math.min(620 + NAME_WIDTH + 4, width - 30);
            // The visible table ends at the scrollbar, 49px short of listWidth; centre that.
            tableWidth = listWidth - 49;
            listLeft = center - tableWidth / 2;
            int contentWidth = listWidth - 10;
            scrollTrackX = listLeft + contentWidth - 44;

            colorX = listLeft + contentWidth - 188;
            colorW = 80;
            statusX = colorX - 74;          // 4px gap
            statusW = 70;
            typeX = statusX - 64;           // 4px gap
            typeW = 60;
            coordX = typeX - 114;           // 4px gap
            coordW = 110;
            nameX = listLeft;
            nameW = NAME_WIDTH;
            dimX = listLeft + NAME_WIDTH + 4;
            dimW = coordX - dimX - 4;
            deleteX = listLeft + contentWidth - 104;
            deleteW = 52;

            lineDY = 0;
            rowHeight = 24;
            headerHeight = 24;
        }

        int headerA = listTop;
        int headerB = listTop + lineDY;

        // ---- Header: name column (magnifier toggles between sorting and searching) ----
        nameToggleX = nameX;
        nameToggleY = headerA;

        addRenderableWidget(Button.builder(Component.empty(), b -> {
                nameSearchMode = !nameSearchMode;
                rebuild();

                if (nameSearchMode && nameSearchBox != null) {
                    setFocused(nameSearchBox);
                }
            })
            .bounds(nameX, headerA, 20, 20)
            .build());

        if (nameSearchMode) {
            nameSearchBox = new EditBox(
                font,
                nameX + 24,
                headerA,
                Math.max(30, nameW - 24),
                20,
                Component.literal("Search name")
            );

            nameSearchBox.setHint(Component.literal("Search name..."));
            nameSearchBox.setValue(savedNameSearch);

            nameSearchBox.setResponder(value -> {
                if (!value.equals(savedNameSearch)) {
                    savedNameSearch = value;
                    scrollOffset = 0;
                    rebuild();

                    if (nameSearchBox != null) {
                        setFocused(nameSearchBox);
                    }
                }
            });

            addRenderableWidget(nameSearchBox);

        } else {
            nameSearchBox = null;

            String nameFull = sortAxis.equals("NAME")
                ? (sortDescending ? "Name ↓" : "Name ↑") : "Name";
            String nameShort = sortAxis.equals("NAME")
                ? (sortDescending ? "N↓" : "N↑") : "N";
            String nameLabel = fit(Math.max(30, nameW - 24), nameFull, nameShort);

            addRenderableWidget(Button.builder(
                    Component.literal(nameLabel),
                    b -> changeSort("NAME"))
                .bounds(nameX + 24, headerA, Math.max(30, nameW - 24), 20)
                .build());
        }

        // ---- Header: dimension search / selector ----
        searchToggleX = dimX;
        searchToggleY = headerA;

        addRenderableWidget(Button.builder(Component.empty(), b -> {
                searchMode = !searchMode;
                rebuild();

                if (searchMode && searchBox != null) {
                    setFocused(searchBox);
                }
            })
            .bounds(dimX, headerA, 20, 20)
            .build());

        if (searchMode) {
            searchBox = new EditBox(
                font,
                dimX + 24,
                headerA,
                Math.max(30, dimW - 24),
                20,
                Component.literal("Search dimension")
            );

            searchBox.setHint(Component.literal("Search dimension..."));
            searchBox.setValue(savedSearch);

            searchBox.setResponder(value -> {
                if (!value.equals(savedSearch)) {
                    savedSearch = value;
                    scrollOffset = 0;
                    rebuild();

                    if (searchBox != null) {
                        setFocused(searchBox);
                    }
                }
            });

            addRenderableWidget(searchBox);

        } else {
            searchBox = null;

            addRenderableWidget(Button.builder(
                    Component.literal(fit(Math.max(30, dimW - 24), dimensionFilter, shortDimension(dimensionFilter))),
                    b -> {
                        dimensionFilter = switch (dimensionFilter) {
                            case "ALL" -> "OVERWORLD";
                            case "OVERWORLD" -> "NETHER";
                            case "NETHER" -> "THE END";
                            default -> "ALL";
                        };

                        rememberView();
                        scrollOffset = 0;
                        rebuild();
                    })
                .bounds(dimX + 24, headerA, Math.max(30, dimW - 24), 20)
                .build());
        }

        // ---- Header: coordinate sorting buttons ----
        String xLabel = sortAxis.equals("X")
            ? (sortDescending ? "X ↓" : "X ↑") : "X";

        String yLabel = sortAxis.equals("Y")
            ? (sortDescending ? "Y ↓" : "Y ↑") : "Y";

        String zLabel = sortAxis.equals("Z")
            ? (sortDescending ? "Z ↓" : "Z ↑") : "Z";

        int sortW = compactWidth ? Math.max(20, (coordW - 8) / 3) : 34;
        int sortStep = sortW + 4;

        addRenderableWidget(Button.builder(
                Component.literal(xLabel),
                b -> changeSort("X"))
            .bounds(coordX, headerA, sortW, 20)
            .build());

        addRenderableWidget(Button.builder(
                Component.literal(yLabel),
                b -> changeSort("Y"))
            .bounds(coordX + sortStep, headerA, sortW, 20)
            .build());

        addRenderableWidget(Button.builder(
                Component.literal(zLabel),
                b -> changeSort("Z"))
            .bounds(coordX + sortStep * 2, headerA, sortW, 20)
            .build());

        // ---- Header: REAL / FAKE filter ----
        addRenderableWidget(Button.builder(
                Component.literal(fit(typeW, typeFilter, typeFilter.substring(0, 1))),
                b -> {
                    typeFilter = typeFilter.equals("ALL")
                        ? "REAL"
                        : typeFilter.equals("REAL") ? "FAKE" : "ALL";

                    rememberView();
                    scrollOffset = 0;
                    rebuild();
                })
            .bounds(typeX, headerB, typeW, 20)
            .build());

        // ---- Header: ENABLED / DISABLED filter ----
        addRenderableWidget(Button.builder(
                Component.literal(fit(statusW, statusFilter, statusFilter.equals("ENABLED") ? "ON"
                    : statusFilter.equals("DISABLED") ? "OFF" : statusFilter)),
                b -> {
                    statusFilter = statusFilter.equals("ALL")
                        ? "ENABLED"
                        : statusFilter.equals("ENABLED") ? "DISABLED" : "ALL";

                    rememberView();
                    scrollOffset = 0;
                    rebuild();
                })
            .bounds(statusX, headerB, statusW, 20)
            .build());

        // Beacon rows begin below the header.
        listTop += headerHeight;

        visibleRows = Math.max(0, (listBottom - listTop) / rowHeight);

        List<BeaconBeamPayload> entries = getFilteredEntries();
        totalEntries = entries.size();

        scrollOffset = Math.max(
            0,
            Math.min(scrollOffset, Math.max(0, totalEntries - visibleRows))
        );

        for (int i = scrollOffset;
             i < Math.min(entries.size(), scrollOffset + visibleRows);
             i++) {

            var entry = entries.get(i);
            int row = listTop + (i - scrollOffset) * rowHeight;
            int rowB = row + lineDY;

            Component world = Component.literal(
                compactWidth ? entry.dimension().replace("minecraft:", "") : entry.dimension()
            );

            Component coordinates = Component.literal(
                entry.x() + ", " + entry.y() + ", " + entry.z()
            );

            Component type = Component.literal(
                fit(typeW, entry.realBeam() ? "REAL" : "FAKE", entry.realBeam() ? "R" : "F")
            ).withStyle(
                entry.realBeam() ? ChatFormatting.GREEN : ChatFormatting.RED
            );

            Component status = Component.literal(
                entry.active() ? fit(statusW, "ENABLED", "ON") : fit(statusW, "DISABLED", "OFF")
            ).withStyle(
                entry.active() ? ChatFormatting.GREEN : ChatFormatting.RED
            );

            int c = entry.sections().isEmpty()
                ? 0xFFFFFF
                : entry.sections().get(0).color();

            // Name: click to set or change it.
            String name = ClientBeaconStorage.nameOf(entry);
            Component nameLabel = name.isEmpty()
                ? Component.literal("Set name").withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC)
                : Component.literal(name);
            addRenderableWidget(Button.builder(nameLabel, b -> openName(entry))
                .bounds(nameX, row, nameW, 20)
                .build());

            // World.
            addRenderableWidget(Button.builder(world, b -> {})
                .bounds(dimX, row, dimW, 20)
                .build());

            // Coordinates. Click the coordinates of a fake beam to change them.
            addRenderableWidget(Button.builder(coordinates, b -> {
                    if (!entry.realBeam()) {
                        openCoordinates(entry);
                    }
                })
                .bounds(coordX, row, coordW, 20)
                .build());

            // REAL / FAKE.
            addRenderableWidget(Button.builder(type, b -> {})
                .bounds(typeX, rowB, typeW, 20)
                .build());

            // ENABLED / DISABLED.
            addRenderableWidget(Button.builder(status, b -> {
                    var latest = ClientBeaconStorage.current(entry);
                    ClientBeaconStorage.setEnabled(latest, !latest.active());
                    rebuild();
                })
                .bounds(statusX, rowB, statusW, 20)
                .build());

            // Color button for fake beacons.
            if (!entry.realBeam()) {
                addRenderableWidget(Button.builder(
                        Component.literal(compactWidth ? hex(c) : "Color " + hex(c)),
                        b -> openPicker(entry))
                    .bounds(colorX, rowB, colorW, 20)
                    .build());
            }

            // Delete, for fake beacons only. Real beacons are managed with ENABLED / DISABLED.
            if (!entry.realBeam()) {
                addRenderableWidget(Button.builder(
                        Component.literal(fit(deleteW, "Delete", "Del", "X")),
                        b -> {
                            ClientBeaconStorage.delete(entry);
                            rebuild();
                        })
                    .bounds(deleteX, rowB, deleteW, 20)
                    .build());
            }
        }

        int backWidth = Math.min(200, width - 24);
        addRenderableWidget(Button.builder(Component.literal("Back"), b -> onClose())
            .bounds(center - backWidth / 2, backY, backWidth, 20)
            .build());
    }

    // The first label that fits the button width (8px padding), else the last (shortest) one.
    private String fit(int buttonWidth, String... labels) {
        for (String label : labels) {
            if (font.width(label) + 8 <= buttonWidth) {
                return label;
            }
        }
        return labels[labels.length - 1];
    }

    private static String shortDimension(String filter) {
        return switch (filter) {
            case "OVERWORLD" -> "OW";
            case "NETHER" -> "NETH";
            case "THE END" -> "END";
            default -> filter;
        };
    }

    // Splits a width into parts proportional to the weights, with a fixed gap between parts.
    private static int[] split(int total, int gap, int... weights) {
        int sum = 0;
        for (int weight : weights) {
            sum += weight;
        }
        int available = total - gap * (weights.length - 1);
        int[] result = new int[weights.length];
        int used = 0;
        for (int i = 0; i < weights.length; i++) {
            result[i] = i == weights.length - 1 ? available - used : available * weights[i] / sum;
            used += result[i];
        }
        return result;
    }

    private void changeSort(String axis) {
        if (sortAxis.equals(axis)) {
            sortDescending = !sortDescending;
        } else {
            sortAxis = axis;
            sortDescending = false;
        }

        rememberView();
        scrollOffset = 0;
        rebuild();
    }

    // Save the chosen filters and sort so the manager reopens the way it was left.
    private void rememberView() {
        DistantBeaconsConfig.managerDimension = dimensionFilter;
        DistantBeaconsConfig.managerType = typeFilter;
        DistantBeaconsConfig.managerStatus = statusFilter;
        DistantBeaconsConfig.managerSortAxis = sortAxis;
        DistantBeaconsConfig.managerSortDescending = sortDescending;
        DistantBeaconsConfig.save();
    }

    // A to Z (or Z to A) ignoring case; beacons without a name always come last.
    private Comparator<BeaconBeamPayload> nameComparator() {
        return (a, b) -> {
            String nameA = ClientBeaconStorage.nameOf(a);
            String nameB = ClientBeaconStorage.nameOf(b);
            boolean emptyA = nameA.isEmpty();
            boolean emptyB = nameB.isEmpty();
            if (emptyA != emptyB) {
                return emptyA ? 1 : -1;
            }
            int result = nameA.compareToIgnoreCase(nameB);
            return sortDescending ? -result : result;
        };
    }

    private List<BeaconBeamPayload> getFilteredEntries() {
        String query = savedSearch.trim().toLowerCase(Locale.ROOT);
        String nameQuery = savedNameSearch.trim().toLowerCase(Locale.ROOT);

        List<BeaconBeamPayload> result = new ArrayList<>();

        for (BeaconBeamPayload entry : ClientBeaconStorage.getBeacons()) {
            String dimension = entry.dimension().toLowerCase(Locale.ROOT);
            String name = ClientBeaconStorage.nameOf(entry).toLowerCase(Locale.ROOT);

            if (nameSearchMode && !nameQuery.isEmpty() && !name.contains(nameQuery)) {
                continue;
            }

            if (searchMode) {
                if (!query.isEmpty() && !dimension.contains(query)) {
                    continue;
                }
            } else if (!dimensionMatchesPreset(dimension)) {
                continue;
            }

            if (typeFilter.equals("REAL") && !entry.realBeam()) {
                continue;
            }

            if (typeFilter.equals("FAKE") && entry.realBeam()) {
                continue;
            }

            if (statusFilter.equals("ENABLED") && !entry.active()) {
                continue;
            }

            if (statusFilter.equals("DISABLED") && entry.active()) {
                continue;
            }

            result.add(entry);
        }

        Comparator<BeaconBeamPayload> comparator = switch (sortAxis) {
            case "Y" -> Comparator.comparingInt(BeaconBeamPayload::y);
            case "Z" -> Comparator.comparingInt(BeaconBeamPayload::z);
            case "NAME" -> nameComparator();
            default -> Comparator.comparingInt(BeaconBeamPayload::x);
        };

        // The name comparator handles its own direction so unnamed beacons stay last.
        if (sortDescending && !sortAxis.equals("NAME")) {
            comparator = comparator.reversed();
        }

        result.sort(
            comparator
                .thenComparing(BeaconBeamPayload::dimension)
                .thenComparingInt(BeaconBeamPayload::x)
                .thenComparingInt(BeaconBeamPayload::y)
                .thenComparingInt(BeaconBeamPayload::z)
        );

        return result;
    }

    private boolean dimensionMatchesPreset(String dimension) {
        return switch (dimensionFilter) {
            case "OVERWORLD" -> dimension.equals("minecraft:overworld");
            case "NETHER" -> dimension.equals("minecraft:the_nether");
            case "THE END" -> dimension.equals("minecraft:the_end");
            default -> true;
        };
    }

    private String hex(int c) {
        return String.format("#%06X", c & 0xffffff);
    }

    private EditBox field(int x, int y, int w, String hint) {
        EditBox e = new EditBox(
            font, x, y, w, 20, Component.literal(hint)
        );

        e.setHint(Component.literal(hint));
        return e;
    }

    /**
     * Index of the first section to display. The white base section is hidden only when
     * stained glass sits directly on the beacon; with at least one block of gap it is shown.
     * If that has never been observed, nothing is hidden (never guess from section heights).
     */
    private static int firstVisibleSection(BeaconBeamPayload entry) {
        if (!entry.realBeam() || entry.sections().size() < 2) {
            return 0;
        }
        Boolean glassDirect = ClientBeaconStorage.glassDirectlyAbove(entry);
        return glassDirect != null && glassDirect ? 1 : 0;
    }

    private void openName(BeaconBeamPayload entry) {
        saveFormValues();
        minecraft.gui.setScreen(new BeaconNameScreen(
            this,
            ClientBeaconStorage.nameOf(entry),
            name -> ClientBeaconStorage.setName(entry, name)
        ));
    }

    private void openCoordinates(BeaconBeamPayload entry) {
        saveFormValues();

        BeaconBeamPayload latest = ClientBeaconStorage.current(entry);
        minecraft.gui.setScreen(new BeaconCoordinatesScreen(
            this,
            latest.x(), latest.y(), latest.z(),
            (x, y, z) -> ClientBeaconStorage.moveManual(entry, x, y, z)
        ));
    }

    private void openPicker(BeaconBeamPayload entry) {
        int current = entry == null
            ? selectedColor
            : (entry.sections().isEmpty()
                ? 0xffffff
                : entry.sections().get(0).color());

        saveFormValues();

        minecraft.gui.setScreen(new BeaconColorPickerScreen(
            this,
            current,
            color -> {
                if (entry == null) {
                    selectedColor = color;
                } else {
                    ClientBeaconStorage.setManualColor(entry, color);
                }
            }
        ));
    }

    private void addBeam() {
        try {
            int x = Integer.parseInt(xBox.getValue().trim());
            int y = Integer.parseInt(yBox.getValue().trim());
            int z = Integer.parseInt(zBox.getValue().trim());

            String dim = dimensionBox.getValue().trim();

            if (dim.isEmpty()) {
                dim = minecraft.level == null
                    ? "minecraft:overworld"
                    : minecraft.level.dimension().identifier().toString();
            }

            ClientBeaconStorage.addManual(dim, x, y, z, selectedColor, formNameBox.getValue());

            // The beam is added, so the form goes back to its defaults: empty boxes, white color.
            formNameBox.setValue("");
            xBox.setValue("");
            yBox.setValue("");
            zBox.setValue("");
            dimensionBox.setValue("");
            savedFormName = "";
            savedX = "";
            savedY = "";
            savedZ = "";
            savedDimension = "";
            selectedColor = 0xFFFFFF;

            rebuild();

        } catch (Exception ignored) {
        }
    }

    private void drawMagnifier(GuiGraphicsExtractor g, int ix, int iy) {
        int iconColor = 0xFFFFFFFF;
        int cutout = 0xFF555555;

        g.fill(ix + 6, iy + 5, ix + 12, iy + 6, iconColor);
        g.fill(ix + 5, iy + 6, ix + 6, iy + 11, iconColor);
        g.fill(ix + 12, iy + 6, ix + 13, iy + 11, iconColor);
        g.fill(ix + 6, iy + 11, ix + 12, iy + 12, iconColor);
        g.fill(ix + 6, iy + 6, ix + 12, iy + 11, cutout);
        g.fill(ix + 12, iy + 12, ix + 16, iy + 16, iconColor);
    }

    private void saveFormValues() {
        if (formNameBox != null) savedFormName = formNameBox.getValue();
        if (xBox != null) savedX = xBox.getValue();
        if (yBox != null) savedY = yBox.getValue();
        if (zBox != null) savedZ = zBox.getValue();
        if (dimensionBox != null) savedDimension = dimensionBox.getValue();
    }

    private void rebuild() {
        saveFormValues();
        clearWidgets();
        init();
    }

    @Override
    public void extractRenderState(
        GuiGraphicsExtractor g,
        int mx,
        int my,
        float pt
    ) {
        super.extractRenderState(g, mx, my, pt);

        g.centeredText(font, title, width / 2, titleY, 0xFFFFFFFF);

        if (showSubtitle) {
            g.centeredText(
                font,
                Component.literal(
                    "Fake beacon colors are editable; real beacon colors are display-only"
                ),
                width / 2,
                36,
                0xFFAAAAAA
            );
        }

        // Pixel-style magnifying-glass icons (dimension search and name search).
        drawMagnifier(g, searchToggleX, searchToggleY);
        drawMagnifier(g, nameToggleX, nameToggleY);

        // Preview of the color chosen for the add-beam form.
        if (formVisible) {
            int previewX = formLeft + formW - 24;
            int previewY = formY + 26;

            g.fill(previewX, previewY, previewX + 24, previewY + 20, 0xFF000000 | selectedColor);
        }

        List<BeaconBeamPayload> entries = getFilteredEntries();

        for (int i = scrollOffset;
             i < Math.min(entries.size(), scrollOffset + visibleRows);
             i++) {

            var entry = entries.get(i);

            if (entry.sections().isEmpty()) {
                continue;
            }

            int swatchX = colorX;
            int swatchY = listTop + (i - scrollOffset) * rowHeight + lineDY;

            // Hide the default white base section only when the glass sits directly
            // on the beacon (the white section is just the 1-block stub). If there
            // is a gap before the glass, the white section is real and is shown.
            int firstSection = firstVisibleSection(entry);
            int sectionCount = entry.sections().size() - firstSection;

            for (int section = 0; section < sectionCount; section++) {
                int sectionLeft = swatchX + (colorW * section) / sectionCount;
                int sectionRight = swatchX + (colorW * (section + 1)) / sectionCount;

                g.fill(
                    sectionLeft,
                    swatchY,
                    sectionRight,
                    swatchY + 20,
                    0xFF000000 | entry.sections()
                        .get(section + firstSection).color()
                );
            }
        }

        // Scrollbar.
        if (totalEntries > visibleRows && visibleRows > 0) {
            int trackX = scrollTrackX;
            int trackHeight = listBottom - listTop - 2;

            int thumbHeight = Math.max(
                18,
                trackHeight * visibleRows / totalEntries
            );

            int maxScroll = totalEntries - visibleRows;

            int thumbY = listTop + 1
                + (trackHeight - thumbHeight) * scrollOffset / maxScroll;

            g.fill(trackX, listTop, trackX + 5, listBottom, 0xFF333333);
            g.fill(trackX, thumbY, trackX + 5, thumbY + thumbHeight, 0xFFBBBBBB);
        }
    }

    @Override
    public boolean mouseScrolled(
        double mouseX,
        double mouseY,
        double scrollX,
        double scrollY
    ) {
        if (mouseX >= listLeft
            && mouseX <= listLeft + tableWidth
            && mouseY >= listTop
            && mouseY <= listBottom
            && totalEntries > visibleRows) {

            int maxScroll = Math.max(0, totalEntries - visibleRows);

            scrollOffset = Math.max(
                0,
                Math.min(
                    maxScroll,
                    scrollOffset - (int) Math.signum(scrollY) * 3
                )
            );

            rebuild();
            return true;
        }

        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    @Override
    public void onClose() {
        if (minecraft != null) {
            minecraft.gui.setScreen(parent);
        }
    }
}