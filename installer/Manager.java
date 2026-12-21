import aml.Plan;
import aml.LoadOrder;
import java.awt.datatransfer.*;
import aml.ModImport;
import javax.swing.filechooser.FileNameExtensionFilter;
import javax.swing.*;
import javax.swing.table.*;
import javax.imageio.ImageIO;
import java.awt.event.MouseEvent;
import java.awt.*;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.jar.*;
import java.util.regex.*;

public final class Manager extends JPanel {
    final Path root;
    final String game,parent;
    static final int ROW=34;
    final DefaultTableModel rows=new DefaultTableModel(new String[]{"Enabled","Mod","Version","Description","Load Order","Status"},0) {
        public Class<?> getColumnClass(int c) { return c==0?Boolean.class:String.class; }
        public boolean isCellEditable(int r,int c) { return c==0; }
        public void setValueAt(Object value,int r,int c) {
            if (c>=4) { super.setValueAt(value,r,c); return; }
            if (c!=0 || value.equals(getValueAt(r,c))) return;
            boolean enabled=Boolean.TRUE.equals(value);
            String filename=names.get(r);
            Path dir=root.resolve("mods");
            try {
                Files.move(dir.resolve(filename+(enabled?".off":"")),dir.resolve(filename+(enabled?"":".off")));
                super.setValueAt(value,r,0);
                String label=String.valueOf(getValueAt(r,1));
                diagnostics();
                select(names.indexOf(filename));
                selection();
                updateBulkButtons();
                feedback(label+(enabled?" enabled.":" disabled.")+" Changes apply on the next launch.");
            } catch (IOException ex) {
                feedback("Could not change "+filename+". Close Airships and refresh. "+ex.getMessage());
                fireTableCellUpdated(r,0);
            }
        }
    };
    final JTable mods=new JTable(rows) {
        public String getToolTipText(MouseEvent event) {
            int r=rowAtPoint(event.getPoint());
            if (r<0) return null;
            int c=convertColumnIndexToModel(columnAtPoint(event.getPoint()));
            if (c==0) return "Check to enable on the next launch. Uncheck to disable.";
            if (c==4) return "Mods load from top to bottom. A dash means this mod will not load.";
            return names.get(r)+"   "+rows.getValueAt(r,5)+"   "+rows.getValueAt(r,3);
        }
    };
    final JTextArea output=new JTextArea(2,36);
    final JScrollPane messages=new JScrollPane(output);
    final JLabel status=new JLabel();
    final ArrayList<String> names=new ArrayList<>();

    final ArrayList<String> modIds=new ArrayList<>();
    final Color navy=new Color(26,45,65), teal=new Color(0,103,103);
    final Map<String,JButton> buttons=new LinkedHashMap<>();
    final JLabel count=new JLabel();
    final JScrollPane list=new JScrollPane(mods);
    final boolean installedKit;
    boolean safe, attached;
    Plan plan;

    JPanel row() {
        JPanel p=new JPanel(new FlowLayout(FlowLayout.LEFT,5,2));
        p.setOpaque(false);
        return p;
    }

    JPanel section(String title) {
        JPanel panel=row();
        panel.setBorder(BorderFactory.createMatteBorder(1,0,0,0,new Color(208,219,225)));
        JLabel label=new JLabel(title);
        label.setForeground(new Color(76,98,114));
        label.setFont(label.getFont().deriveFont(Font.BOLD,11f));
        label.setPreferredSize(new Dimension(75,26));
        panel.add(label);
        return panel;
    }

    JButton button(JPanel group,String action,String text,String tip) {
        JButton b=new JButton(text);
        b.setToolTipText(tip);
        b.setContentAreaFilled(false);
        b.setOpaque(true);
        b.setFont(b.getFont().deriveFont(Font.BOLD,12f));
        boolean primary=action.equals("Import") || action.equals("Install");
        boolean link=Arrays.asList("Folder","Config","Logs","History","Refresh").contains(action);
        boolean play=action.equals("Launch");
        Color bg=play ? new Color(23,83,103) : primary ? teal : link ? getBackground() : Color.WHITE;
        b.setBackground(bg);
        b.setForeground(primary || play ? Color.WHITE :
                action.equals("Remove") || action.equals("Uninstall") ? new Color(148,52,46) : navy);
        b.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(
                primary ? teal : new Color(193,207,215)),
                BorderFactory.createEmptyBorder(6,10,6,10)));
        b.getModel().addChangeListener(e->b.setBackground(b.getModel().isRollover() && b.isEnabled()
                ? (play ? new Color(0,109,112) : primary ? teal.darker() : new Color(223,238,241)) : bg));
        if (link) {
            b.setForeground(teal);
            b.setBorder(BorderFactory.createEmptyBorder(5,8,5,8));
        }
        b.setRolloverEnabled(true);
        b.addActionListener(e->run(b.getActionCommand()));
        b.setActionCommand(action);
        buttons.put(action,b);
        if (group!=null) group.add(b);
        return b;
    }

    void arrow(JPanel group,String action,String tip,boolean down,boolean twice) {
        JButton b=button(group,action,"",tip);
        b.getAccessibleContext().setAccessibleName(tip);
        b.setBorder(BorderFactory.createEmptyBorder());
        b.setPreferredSize(new Dimension(30,30));
        Icon icon=new Icon() {
            public int getIconWidth() { return 16; }
            public int getIconHeight() { return 16; }
            public void paintIcon(Component source,Graphics graphics,int x,int y) {
                Graphics2D g=(Graphics2D)graphics.create();
                g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
                g.translate(x,y);
                if (down) g.rotate(Math.PI,8,8);
                g.setColor(source.isEnabled()?navy:new Color(166,180,190));
                for (int n=0;n<(twice?2:1);n++) {
                    int top=twice?1+n*7:4;
                    g.fillPolygon(new int[]{1,8,15},new int[]{top+6,top,top+6},3);
                }
                g.dispose();
            }
        };
        b.setIcon(icon);
        b.setDisabledIcon(icon);
    }

    Manager(String game,String parent) {
        super(new BorderLayout(0,6));
        this.game=game;
        this.parent=parent;
        root=Paths.get(game,"AML");
        installedKit=root.toFile().equals(new File(System.getProperty("user.dir")));
        setBackground(new Color(244,247,249));
        Font uiFont=new Font("Segoe UI",Font.PLAIN,13);
        JPanel header=new JPanel(new BorderLayout(14,0));
        header.setBackground(navy);
        header.setBorder(BorderFactory.createEmptyBorder(9,16,9,12));
        count.setFont(uiFont.deriveFont(Font.BOLD,17f));
        count.setForeground(Color.WHITE);
        count.setToolTipText("Installed includes disabled mods. Loaded counts successful starts on the last recorded AML launch. A dash means no report.");
        status.setFont(uiFont.deriveFont(Font.BOLD,12f));
        status.setHorizontalAlignment(SwingConstants.RIGHT);
        status.setToolTipText("Launch configuration for "+game);
        header.add(count,BorderLayout.WEST);
        header.add(status);
        JButton refresh=button(null,"Refresh","Refresh","Rescan installed JARs without executing them.");
        header.add(refresh,BorderLayout.EAST);
        add(header,BorderLayout.NORTH);

        JPanel body=new JPanel(new BorderLayout(0,4));
        body.setOpaque(false);
        body.setBorder(BorderFactory.createEmptyBorder(0,10,5,10));
        JPanel toolbar=section("LOADER");
        button(toolbar,"Install","Enable AML","Reconnect the installed loader to Steam launches.");
        button(toolbar,"Disable","Disable AML","Detach the loader without deleting files or settings.");
        button(toolbar,"Uninstall","Uninstall AML","Remove the loader and manager. Keep mod files, settings and logs.");

        JPanel library=new JPanel(new BorderLayout(0,4));
        library.setOpaque(false);
        mods.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        mods.setRowHeight(ROW);
        mods.setFont(uiFont);
        mods.setShowGrid(false);
        mods.getAccessibleContext().setAccessibleName("Installed mods");
        output.getAccessibleContext().setAccessibleName("Action result");
        mods.setIntercellSpacing(new Dimension(0,0));
        mods.setFillsViewportHeight(true);
        mods.setSelectionBackground(new Color(210,238,235));
        mods.setSelectionForeground(navy);
        mods.getTableHeader().setReorderingAllowed(false);
        mods.getTableHeader().setResizingAllowed(false);
        mods.getTableHeader().setPreferredSize(new Dimension(0,28));
        mods.getTableHeader().setDefaultRenderer(new DefaultTableCellRenderer() {
            public Component getTableCellRendererComponent(JTable t,Object v,boolean selected,boolean focus,int r,int c) {
                super.getTableCellRendererComponent(t,v,false,false,r,c);
                setFont(uiFont.deriveFont(Font.BOLD,12f));
                setBackground(new Color(224,232,238));
                setForeground(navy);
                setBorder(BorderFactory.createEmptyBorder(0,12,0,6));
                return this;
            }
        });
        int[] widths={78,250,86,0,100,310};
        for (int c=0;c<widths.length;c++) {
            TableColumn col=mods.getColumnModel().getColumn(c);
            col.setPreferredWidth(widths[c]);
            col.setMinWidth(c==1?148:c==5?192:widths[c]);
            if (c==0 || c==2 || c==4) col.setMaxWidth(widths[c]);
        }
        // Descriptions remain accessible through tooltips.
        mods.removeColumn(mods.getColumnModel().getColumn(3));
        mods.moveColumn(3,0);
        mods.getTableHeader().setToolTipText("Load order for the next launch. Dependencies load first.");
        mods.setDefaultRenderer(Object.class,new DefaultTableCellRenderer() {
            public Component getTableCellRendererComponent(JTable t,Object v,boolean selected,boolean focus,int r,int c) {
                // Metadata is plain text, never Swing HTML.
                putClientProperty("html.disable",Boolean.TRUE);
                super.getTableCellRendererComponent(t,v,selected,focus,r,c);
                boolean on=Boolean.TRUE.equals(rows.getValueAt(r,0));
                int field=t.convertColumnIndexToModel(c);
                setFont(uiFont.deriveFont(field==1 || field==4 || field==5?Font.BOLD:Font.PLAIN,field==5?12f:13f));
                setHorizontalAlignment(field==4?SwingConstants.CENTER:SwingConstants.LEFT);
                Color ink=on && field==1?navy:new Color(77,94,110);
                if (field==4 && on) ink=teal;
                if (field==5 && on) {
                    String text=String.valueOf(v);
                    ink="Ready".equals(text)?teal:text.startsWith("Last") || !"-".equals(rows.getValueAt(r,4))
                        ?new Color(142,78,0):new Color(158,44,40);
                }
                setForeground(ink);
                setBackground(selected?t.getSelectionBackground():r%2==0?Color.WHITE:new Color(236,242,246));
                setBorder(BorderFactory.createCompoundBorder(
                    BorderFactory.createMatteBorder(0,3,0,0,selected && c==0?teal:getBackground()),
                    BorderFactory.createEmptyBorder(0,9,0,6)));
                return this;
            }
        });
        JCheckBox check=new JCheckBox();
        check.setHorizontalAlignment(SwingConstants.CENTER);
        check.setOpaque(true);
        mods.setDefaultRenderer(Boolean.class,(table,value,selected,focus,r,c)->{
            check.setSelected(Boolean.TRUE.equals(value));
            check.setBackground(selected?table.getSelectionBackground():r%2==0?Color.WHITE:new Color(236,242,246));
            check.setBorderPainted(true);
            check.setBorder(BorderFactory.createEmptyBorder());
            return check;
        });
        mods.getInputMap().put(KeyStroke.getKeyStroke("SPACE"),"toggleMod");
        mods.getActionMap().put("toggleMod",new AbstractAction() {
            public void actionPerformed(java.awt.event.ActionEvent event) {
                int i=mods.getSelectedRow();
                if (i>=0) rows.setValueAt(!Boolean.TRUE.equals(rows.getValueAt(i,0)),i,0);
            }
        });
        mods.setDropMode(DropMode.INSERT_ROWS);
        if (!GraphicsEnvironment.isHeadless()) mods.setDragEnabled(true);
        mods.setTransferHandler(new TransferHandler() {
            private int source=-1;
            public int getSourceActions(JComponent c) { return MOVE; }
            protected Transferable createTransferable(JComponent c) {
                source=mods.getSelectedRow();
                return source<0?null:new StringSelection(names.get(source));
            }
            public boolean canImport(TransferSupport s) {
                return source>=0 && s.isDrop() && s.getComponent()==mods;
            }
            public boolean importData(TransferSupport s) {
                if (!canImport(s)) return false;
                return dropRow(source,((JTable.DropLocation)s.getDropLocation()).getRow());
            }
            protected void exportDone(JComponent c,Transferable data,int action) { source=-1; }
        });
        mods.getSelectionModel().addListSelectionListener(e->selection());
        list.setHorizontalScrollBarPolicy(ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);
        list.setVerticalScrollBarPolicy(ScrollPaneConstants.VERTICAL_SCROLLBAR_AS_NEEDED);
        list.setColumnHeaderView(mods.getTableHeader());
        list.getViewport().setBackground(Color.WHITE);
        list.setBorder(BorderFactory.createLineBorder(new Color(197,210,219)));
        library.add(list);
        JPanel tools=row();
        button(tools,"Import","Install Mod...","Select a trusted AML mod JAR or a ZIP containing one or more mods.");

        button(tools,"Remove","Remove mod","Delete the selected mod JAR after confirmation.");
        tools.add(Box.createHorizontalStrut(12));
        JPanel arrows=new JPanel(new GridLayout(1,4,1,0));
        arrows.setBackground(new Color(179,198,208));
        arrows.setBorder(BorderFactory.createLineBorder(arrows.getBackground()));
        arrow(arrows,"Top","Move to top",false,true);
        arrow(arrows,"Up","Move up one row",false,false);
        arrow(arrows,"Down","Move down one row",true,false);
        arrow(arrows,"Bottom","Move to bottom",true,true);
        tools.add(arrows);
        button(tools,"Auto","Automatic Order","Use required and optional dependencies, then mod IDs. Asks before discarding your custom order.");
        tools.add(Box.createHorizontalStrut(8));
        button(tools,"EnableAll","Enable all","Check every installed mod. Dependency and compatibility checks still apply.");
        button(tools,"DisableAll","Disable all","Uncheck every mod. AML stays attached and keeps your settings and load order.");
        JPanel folders=section("TOOLS");
        button(folders,"Folder","Mods","Open the installed Java mods folder.");
        button(folders,"Config","Configuration","Open per-mod settings.");
        button(folders,"History","Last launch","View the actual initialization order and failures from the previous AML start.");
        button(folders,"Logs","Logs","Inspect startup and compatibility diagnostics.");
        JPanel controls=new JPanel(new GridLayout(2,1,0,3));
        controls.setOpaque(false);
        controls.add(toolbar);
        controls.add(folders);
        JPanel lower=new JPanel(new BorderLayout(12,0));
        lower.setOpaque(false);
        lower.add(controls);
        JButton launch=button(null,"Launch","Launch game","Start Airships through Steam unless it is already running.");
        launch.setFont(uiFont.deriveFont(Font.BOLD,17f));
        launch.setIcon(new Icon() {
            public int getIconWidth() { return 16; }
            public int getIconHeight() { return 18; }
            public void paintIcon(Component c,Graphics g,int x,int y) {
                Graphics2D pen=(Graphics2D)g.create();
                pen.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
                pen.setColor(c.getForeground());
                pen.fillPolygon(new int[]{x,x,x+14},new int[]{y,y+18,y+9},3);
                pen.dispose();
            }
        });
        launch.setIconTextGap(9);
        launch.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(new Color(19,68,85)),
            BorderFactory.createEmptyBorder(0,22,0,22)));
        lower.add(launch,BorderLayout.EAST);
        JPanel groups=new JPanel(new BorderLayout(0,3));
        groups.setOpaque(false);
        groups.add(tools,BorderLayout.NORTH);
        groups.add(lower);
        setMinimumSize(new Dimension(Math.max(680,groups.getPreferredSize().width+28),326));
        library.add(groups,BorderLayout.SOUTH);
        body.add(library);
        output.setEditable(false);
        output.setLineWrap(true);
        output.setWrapStyleWord(true);
        output.setBackground(getBackground());
        output.setForeground(navy);
        output.setFont(uiFont);
        output.setFocusable(true);
        output.setMargin(new Insets(2,6,2,6));
        output.setText("Mods load from top to bottom. Drag a row to change the order. Dependencies load first.");
        messages.setHorizontalScrollBarPolicy(ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);
        messages.setPreferredSize(new Dimension(0,output.getFontMetrics(uiFont).getHeight()*2+10));
        messages.setBorder(null);
        body.add(messages,BorderLayout.SOUTH);
        add(body);
        refresh();
        setPreferredSize(new Dimension(Math.max(800,getMinimumSize().width),326+ROW*Math.min(6,Math.max(0,rows.getRowCount()-2))));
    }

    int activeCount() {
        int n=0;
        while (n<rows.getRowCount() && !"-".equals(rows.getValueAt(n,4)) && rows.getValueAt(n,4)!=null) n++;
        return n;
    }

    void selection() {
        int i=mods.getSelectedRow(), size=activeCount();
        buttons.get("Remove").setEnabled(i>=0);
        buttons.get("Up").setEnabled(i>0 && i<size);
        buttons.get("Top").setEnabled(i>0 && i<size);
        buttons.get("Down").setEnabled(i>=0 && i<size-1);
        buttons.get("Bottom").setEnabled(i>=0 && i<size-1);
        buttons.get("Auto").setEnabled(Files.exists(root.resolve("load-order.txt")));
    }

    boolean dropRow(int from,int insertion) {
        return moveMod(from,insertion>from?insertion-1:insertion);
    }

    boolean moveMod(int from,int to) {
        int size=activeCount();
        if (from<0 || from>=size || plan==null) {
            feedback("Only numbered mods can be moved. Check the mod's status.");
            return false;
        }
        to=Math.max(0,Math.min(to,size-1));
        if (from==to) return false;
        ArrayList<String> order=new ArrayList<>(modIds.subList(0,size));
        order.add(to,order.remove(from));
        String constraint=plan.constraint(order);
        if (constraint!=null) {
            select(from);
            feedback(constraint);
            return false;
        }
        try {
            // Keep inactive IDs in the saved preference without admitting malformed entries.
            for (String id:modIds.subList(size,modIds.size()))
                if (id.matches("[a-z][a-z0-9_-]{0,62}") && !order.contains(id)) order.add(id);
            LoadOrder.save(root,order);
            String filename=names.get(from);
            diagnostics();
            select(names.indexOf(filename));
            selection();
            feedback("Load order saved for the next launch.");
            return true;
        } catch (IOException e) { feedback(e.getMessage()); return false; }
    }

    void relocate(int from,int to) {
        modIds.add(to,modIds.remove(from));
        names.add(to,names.remove(from));
        rows.moveRow(from,from,to);
    }

    void applyOrder() {
        try {
            ArrayList<String> sorted=new ArrayList<>(modIds);
            sorted.sort(LoadOrder.read(root));
            for (int i=0;i<sorted.size();i++) {
                int j=i;
                while (!modIds.get(j).equals(sorted.get(i))) j++;
                if (i!=j) relocate(j,i);
            }
        } catch (IOException ex) { output.append("Cannot read load order: "+ex.getMessage()); }
    }

    void diagnostics() {
        plan=null;
        try { plan=Plan.preview(root,Paths.get(game),attached); }
        catch (Exception ex) { output.append("Order unavailable: "+ex.getMessage()); }
        for (int i=0;i<names.size();i++) {
            boolean on=Boolean.TRUE.equals(rows.getValueAt(i,0));
            String id=modIds.get(i);
            String detail=!on?"Disabled":plan==null?"Check unavailable":plan.detail(id,names.get(i));
            rows.setValueAt(on && plan!=null?plan.next(id):"-",i,4);
            rows.setValueAt(safe && on?"Paused by CLI":detail,i,5);
        }
        // Stable sort leaves blocked and disabled entries together below the load list.
        for (int i=1;i<names.size();i++) {
            String rank=String.valueOf(rows.getValueAt(i,4));
            if ("-".equals(rank)) continue;
            int j=i;
            while (j>0) {
                String prior=String.valueOf(rows.getValueAt(j-1,4));
                if (!"-".equals(prior) && Integer.parseInt(prior)<Integer.parseInt(rank)) break;
                j--;
            }
            if (j<i) relocate(i,j);
        }
    }

    void updateBulkButtons() {
        int checked=0;
        for (int i=0;i<rows.getRowCount();i++)
            if (Boolean.TRUE.equals(rows.getValueAt(i,0))) checked++;
        buttons.get("EnableAll").setEnabled(checked<rows.getRowCount());
        buttons.get("DisableAll").setEnabled(checked>0);
    }

    void setAll(boolean enable) {
        Path dir=root.resolve("mods");
        Map<Path,Path> changes=new LinkedHashMap<>();
        Deque<Path> moved=new ArrayDeque<>();
        try {
            for (int i=0;i<names.size();i++) {
                if (Boolean.TRUE.equals(rows.getValueAt(i,0))==enable) continue;
                String name=names.get(i);
                Path source=dir.resolve(name+(enable?".off":""));
                Path target=dir.resolve(name+(enable?"":".off"));
                if (!Files.isRegularFile(source,LinkOption.NOFOLLOW_LINKS) ||
                        Files.exists(target,LinkOption.NOFOLLOW_LINKS))
                    throw new IOException("Check the files for "+name+" in the Mods folder.");
                changes.put(source,target);
            }
            for (Map.Entry<Path,Path> change:changes.entrySet()) {
                Files.move(change.getKey(),change.getValue());
                moved.push(change.getKey());
            }
            feedback((enable?"All mods checked. Compatibility checks still apply.":"All mods unchecked. AML stays installed.")+" Changes apply on the next launch.\n");
        } catch (IOException failure) {
            boolean restored=true;
            for (Path original:moved) {
                try { Files.move(changes.get(original),original); }
                catch (IOException rollback) { restored=false; }
            }
            feedback((restored?"No changes made. ":"Some changes could not be undone. Check the list. ")+failure.getMessage()+"\n");
        }
        refresh();
    }

    void updateControls() {
        updateBulkButtons();
        buttons.get("Import").setEnabled(Files.isRegularFile(root.resolve("aml-loader.jar")));
        buttons.get("Disable").setEnabled(attached);
        buttons.get("Uninstall").setEnabled(Files.exists(root.resolve("installation.txt")));
        JButton install=buttons.get("Install");
        if (installedKit) {
            install.setText(attached?"AML enabled":"Enable AML");
            install.setToolTipText("Reconnect the installed loader. Run a downloaded package for updates.");
            install.setVisible(!attached);
        }
        Integer loaded=plan==null?null:plan.loadedLastLaunch();
        count.setText("Installed mods ("+rows.getRowCount()+")     Loaded last launch ("+
            (loaded==null?"\u2014":loaded)+")");
        selection();
        revalidate();
        repaint();
    }

    void select(int index) {
        if (index<0 || index>=rows.getRowCount()) return;
        mods.setRowSelectionInterval(index,index);
        mods.scrollRectToVisible(mods.getCellRect(index,0,true));
    }

    void feedback(String message) {
        output.setText(message.trim());
        output.setCaretPosition(0);
        messages.getViewport().setViewPosition(new Point());
    }

    // Steam and Explorer may spell the same Windows folder with different casing.
    static boolean configured(String config,Path loader) {
        Matcher start=Pattern.compile("\"vmArgs\"\\s*:\\s*\\[").matcher(config);
        if (!start.find()) return false;
        Matcher arg=Pattern.compile("\\s*\"((?:[^\"\\\\]++|\\\\.)*+)\"\\s*([,\\]])").matcher(config);
        int next=start.end();
        while (arg.region(next,config.length()).lookingAt()) {
            String value=arg.group(1).replace("\\\\","\\").replace("\\/","/");
            if (value.startsWith("-javaagent:") &&
                value.substring("-javaagent:".length()).replace('/','\\')
                    .equalsIgnoreCase(loader.toString().replace('/','\\'))) return true;
            if (arg.group(2).equals("]")) break;
            next=arg.end();
        }
        return false;
    }

    void refresh() {
        int previous=mods.getSelectedRow();
        String selected=previous<0?null:names.get(previous);
        rows.setRowCount(0);
        names.clear();
        modIds.clear();
        String state="Loader absent";
        try {
            if (Files.exists(root.resolve("aml-loader.jar"))) {
                String config=new String(Files.readAllBytes(Paths.get(game,"Airships.json")),"UTF-8");
                state=configured(config,root.resolve("aml-loader.jar"))
                    ? "AML configured" : "AML detached";
            }
        } catch (IOException e) { state="Cannot read launcher settings"; }
        safe=Files.exists(root.resolve("safe-mode"));
        attached=state.equals("AML configured");
        status.setForeground(attached && !safe?new Color(151,235,214):new Color(255,215,146));
        status.setText(state
            +(safe?"    Mods paused by CLI":""));
        status.setToolTipText(safe?"Run AML.cmd -Action Normal in the game folder to resume mods.":"Launch configuration for "+game);
        File[] files=root.resolve("mods").toFile().listFiles(f->f.getName().matches(".*\\.jar(\\.off)?"));
        if (files==null) files=new File[0];
        Arrays.sort(files);
        Set<String> ids=new HashSet<>();
        Map<String,String> deps=new TreeMap<>();
        for (File f:files) {
            boolean off=f.getName().endsWith(".off");
            names.add(f.getName().replaceFirst("\\.off$",""));
            try (JarFile jar=new JarFile(f)) {
                JarEntry e=jar.getJarEntry("aml.properties");
                if (e==null || e.getSize()>16384) throw new IOException();
                Properties p=new Properties();
                p.load(new InputStreamReader(jar.getInputStream(e),"UTF-8"));
                String id=p.getProperty("id","");
                if (!off) {
                    if (!ids.add(id)) output.append("Duplicate ID: "+id+"\n");
                    deps.put(id,p.getProperty("requires",""));
                    if (!"0.1".equals(p.getProperty("api"))) output.append(id+" requires another API\n");
                }
                modIds.add(id);
                rows.addRow(new Object[]{!off,p.getProperty("name",id),
                    p.getProperty("version",""),p.getProperty("description","")});
            } catch (Exception ex) {
                modIds.add("");
                rows.addRow(new Object[]{!off,f.getName(),"","Cannot read mod metadata"});
            }
        }
        deps.forEach((id,list)->{
            for(String dep:list.split(",")) if (!dep.isEmpty()&&!ids.contains(dep)) output.append(id+" needs "+dep+"\n");
        });
        applyOrder();
        diagnostics();
        int match=names.indexOf(selected);
        select(match>=0?match:Math.max(0,Math.min(previous,names.size()-1)));
        updateControls();
        if (output.getText().trim().isEmpty())
            output.setText(names.isEmpty()?"Use Install Mod to add a trusted JAR or ZIP.":"Mod list refreshed.");
        feedback(output.getText());
    }

    void chooseMod() {
        JFileChooser picker=new JFileChooser();
        picker.setDialogTitle("Install an AML mod");
        picker.setAcceptAllFileFilterUsed(false);
        picker.setFileFilter(new FileNameExtensionFilter("AML mods (*.jar, *.zip)","jar","zip"));
        if (picker.showDialog(this,"Select")!=JFileChooser.APPROVE_OPTION) return;
        Path source=picker.getSelectedFile().toPath();
        feedback("Inspecting package...");
        Window owner=SwingUtilities.getWindowAncestor(this);
        JDialog wait=new JDialog(owner,"Inspecting package",Dialog.ModalityType.APPLICATION_MODAL);
        wait.setDefaultCloseOperation(JDialog.DO_NOTHING_ON_CLOSE);
        JProgressBar progress=new JProgressBar();
        progress.setIndeterminate(true);
        wait.add(progress);
        wait.pack();
        wait.setLocationRelativeTo(this);
        new SwingWorker<ModImport,Void>() {
            protected ModImport doInBackground() throws Exception {
                return new ModImport(root.resolve("mods"),source);
            }
            protected void done() {
                wait.dispose();
                output.setText("");
                try (ModImport pack=get()) {
                    ModImport.Candidate[] options=pack.options();
                    ModImport.Candidate mod=options.length==1 ? options[0] :
                        (ModImport.Candidate)JOptionPane.showInputDialog(Manager.this,
                            "Choose one AML mod to install:","Package contents",JOptionPane.QUESTION_MESSAGE,
                            null,options,options[0]);
                    if (mod==null) return;
                    Path target=pack.destination(mod);
                    boolean update=Files.exists(target);
                    String action=update ? "Replace "+target.getFileName()+" with" : "Install";
                    String message=action+" "+mod+"?\n\nJava mods run with your Windows permissions."
                        +"\nOnly continue if you trust the source and Airships is closed.";
                    if (JOptionPane.showConfirmDialog(Manager.this,message,"Confirm mod installation",
                            JOptionPane.YES_NO_OPTION,JOptionPane.WARNING_MESSAGE)!=JOptionPane.YES_OPTION) return;
                    pack.install(mod,target,update);
                    String name=target.getFileName().toString();
                    output.setText((update?"Updated ":"Installed ")+mod.id()+
                        (name.endsWith(".off")?". Still disabled.":". Changes apply next launch.")+"\n");
                    refresh();
                    int index=names.indexOf(name.replaceFirst("\\.off$",""));
                    if (index>=0) {
                        select(index);
                    }
                } catch (Exception e) {
                    Throwable cause=e.getCause()==null?e:e.getCause();
                    JOptionPane.showMessageDialog(Manager.this,"Could not install this mod.\n"+cause.getMessage(),
                        "Installation failed",JOptionPane.ERROR_MESSAGE);
                }
            }
        }.execute();
        wait.setVisible(true);
    }

    void history() throws IOException {
        Path path=root.resolve("last-load.properties");
        Properties last=new Properties();
        if (Files.exists(path)) try (InputStream in=Files.newInputStream(path)) { last.load(in); }
        Map<Integer,String> loaded=new TreeMap<>();
        StringBuilder issues=new StringBuilder();
        for (String key:new TreeSet<>(last.stringPropertyNames())) {
            String value=last.getProperty(key);
            if (key.startsWith("order.")) loaded.put(Integer.valueOf(value),key.substring(6));
            if (key.startsWith("failure.")) issues.append(key.substring(8)).append(": ").append(value).append('\n');
            if (key.startsWith("overlap.")) issues.append(key.substring(8)).append(" shared a target with ").append(value).append('\n');
        }
        StringBuilder details=new StringBuilder();
        loaded.forEach((n,id)->details.append(n).append(".  ").append(id).append('\n'));
        if (loaded.isEmpty()) details.append("No successful mod loads recorded.\n");
        if (issues.length()>0) details.append("\nDiagnostics\n").append(issues);
        JTextArea text=new JTextArea(details.toString(),Math.min(16,loaded.size()+5),44);
        text.setEditable(false);
        text.setLineWrap(true);
        text.setWrapStyleWord(true);
        text.setCaretPosition(0);
        JOptionPane.showMessageDialog(this,new JScrollPane(text),"Last recorded AML launch",JOptionPane.PLAIN_MESSAGE);
    }

    java.util.function.BooleanSupplier confirmAutomaticOrder = () -> {
        String[] choices={"Use Automatic Order","Cancel"};
        return JOptionPane.showOptionDialog(this,
            "Discard your saved custom order? This cannot be undone.\n\n"+
            "AML loads required dependencies first and prefers optional ones when available.\n"+
            "Mod IDs break ties. Your enabled mods will stay the same.",
            "Switch to Automatic Order?",JOptionPane.DEFAULT_OPTION,JOptionPane.WARNING_MESSAGE,
            null,choices,choices[1])==0;
    };

    void launchGame() {
        JButton launch=buttons.get("Launch");
        if (!launch.isEnabled()) return;
        launch.setEnabled(false);
        feedback("Checking Airships and requesting launch through Steam...");
        new SwingWorker<String,Void>() {
            protected String doInBackground() throws Exception {
                Process child=new ProcessBuilder(System.getenv("SystemRoot")+"\\System32\\WindowsPowerShell\\v1.0\\powershell.exe",
                    "-NoProfile","-NonInteractive","-ExecutionPolicy","Bypass","-File",root.resolve("AML.ps1").toString(),
                    "-Game",game,"-Action","Launch").redirectErrorStream(true).start();
                StringBuilder message=new StringBuilder();
                try (BufferedReader input=new BufferedReader(new InputStreamReader(child.getInputStream()))) {
                    for (String line;(line=input.readLine())!=null;) message.append(line).append('\n');
                }
                if (child.waitFor()!=0) throw new IOException(message.toString());
                return message.toString();
            }
            protected void done() {
                launch.setEnabled(true);
                try { feedback(get()); }
                catch (Exception ex) { feedback("Could not launch Airships. Check Steam. "+ex.getMessage()); }
            }
        }.execute();
    }

    void run(String action) {
        try {
            feedback("");
            int index=mods.getSelectedRow();
            switch (action) {
                case "Launch": launchGame(); return;
                case "EnableAll": setAll(true); return;
                case "DisableAll": setAll(false); return;
                case "History": history(); return;
                case "Top": moveMod(index,0); return;
                case "Up": moveMod(index,index-1); return;
                case "Down": moveMod(index,index+1); return;
                case "Bottom": moveMod(index,names.size()-1); return;
                case "Auto":
                    if (!confirmAutomaticOrder.getAsBoolean()) return;
                    Files.deleteIfExists(root.resolve("load-order.txt"));
                    feedback("Automatic load order restored. Dependencies load first.");
                    refresh();
                    return;
            }
            if ("Import".equals(action)) { chooseMod(); return; }
            if ("Refresh".equals(action)) { refresh(); return; }
            if ("Folder".equals(action)) {
                Desktop.getDesktop().open(Files.createDirectories(root.resolve("mods")).toFile());
                return;
            }
            ArrayList<String> cmd=new ArrayList<>(Arrays.asList(System.getenv("SystemRoot")+"\\System32\\WindowsPowerShell\\v1.0\\powershell.exe",
                "-NoProfile","-ExecutionPolicy","Bypass","-File","AML.ps1","-Game",game,"-InstallParent",parent,"-Action",action));
            if ("Remove".equals(action)) {
                if (mods.getSelectedRow()<0) { output.append("Select a mod first.\n"); return; }
                cmd.add("-Mod");
                cmd.add(names.get(mods.getSelectedRow()));
            }
            if (("Remove".equals(action)||"Uninstall".equals(action)) &&
                JOptionPane.showConfirmDialog(this,"Remove".equals(action)?"Delete "+names.get(mods.getSelectedRow())+"?":"Remove AML? All mods will stop loading.",
                "Confirm",JOptionPane.YES_NO_OPTION)!=JOptionPane.YES_OPTION) return;
            ProcessBuilder pb=new ProcessBuilder(cmd).redirectErrorStream(true);
            Process p=pb.start();
            try (BufferedReader r=new BufferedReader(new InputStreamReader(p.getInputStream()))) {
                for (String line;(line=r.readLine())!=null;) output.append(line+"\n");
            }
            if (p.waitFor()!=0) output.append("Action failed. See above.\n");
            else if (installedKit && action.equals("Uninstall")) {
                SwingUtilities.getWindowAncestor(this).dispose();
                return;
            }
            refresh();

        } catch (Exception ex) { feedback(ex.toString()); }
    }

    static java.util.List<Image> applicationIcons() {
        ArrayList<Image> icons=new ArrayList<>();
        for (int size:new int[]{16,20,24,32,40,48,64,128,256}) {
            String path="/icons/aml-"+size+".png";
            try (InputStream input=Manager.class.getResourceAsStream(path)) {
                if (input==null) continue;
                Image image=ImageIO.read(input);
                if (image!=null) icons.add(image);
            } catch (IOException ignored) {
                // A missing icon must never block recovery from a broken mod.
            }
        }
        return icons;
    }

    public static void main(String[] args) throws Exception {
        File self=new File(Manager.class.getProtectionDomain().getCodeSource().getLocation().toURI());
        if (self.getName().matches("aml-[0-9a-f-]{36}[.]jar")) self.deleteOnExit();
        SwingUtilities.invokeLater(()->{
            try { UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName()); }
            catch (Exception ignored) {}
            ToolTipManager.sharedInstance().setInitialDelay(300);
            JFrame frame=new JFrame("Airships Mod Loader");
            frame.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
            frame.setIconImages(applicationIcons());
            Manager manager=new Manager(args[0],args[1]);
            frame.setContentPane(manager);
            frame.pack();
            Insets edges=frame.getInsets();
            Dimension min=manager.getMinimumSize();
            frame.setMinimumSize(new Dimension(min.width+edges.left+edges.right,min.height+edges.top+edges.bottom));
            frame.setLocationRelativeTo(null);
            frame.setVisible(true);
        });
    }
}
