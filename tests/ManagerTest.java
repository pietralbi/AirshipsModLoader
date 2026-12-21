import javax.swing.*;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.File;
import javax.imageio.ImageIO;

public class ManagerTest {
    static void layout(Container panel) {
        panel.doLayout();
        for (Component child:panel.getComponents()) {
            if (child instanceof JButton && ((JButton)child).getText().length()>0 &&
                ((JButton)child).getToolTipText()==null) throw new AssertionError("Missing tooltip");
            if (child instanceof Container) layout((Container)child);
        }
    }
    static void snapshot(Manager m,String path) {
        layout(m);
        BufferedImage img=new BufferedImage(m.getWidth(),m.getHeight(),BufferedImage.TYPE_INT_RGB);
        Graphics2D g=img.createGraphics();
        m.paint(g);
        g.dispose();
        try { ImageIO.write(img,"png",new File(path)); }
        catch(Exception e) { throw new RuntimeException(e); }
    }

    static void fixture(Manager m,String id,String requires) {
        try (java.util.jar.JarOutputStream jar=new java.util.jar.JarOutputStream(
                java.nio.file.Files.newOutputStream(m.root.resolve("mods/"+id+".jar")))) {
            jar.putNextEntry(new java.util.jar.JarEntry("aml.properties"));
            jar.write(("id="+id+"\nname="+id+"\napi=0.1\nversion=1.0.0\nentrypoint=test.Fake\nrequires="+requires).getBytes("UTF-8"));
            jar.closeEntry();
            jar.putNextEntry(new java.util.jar.JarEntry("test/Fake.class"));
        } catch (Exception ex) { throw new RuntimeException(ex); }
    }

    public static void main(String[] args) throws Exception {
        SwingUtilities.invokeAndWait(()->{
            java.util.List<Image> icons=Manager.applicationIcons();
            int[] sizes={16,20,24,32,40,48,64,128,256};
            if (icons.size()!=sizes.length) throw new AssertionError("Missing manager icon");
            for (int i=0;i<sizes.length;i++) {
                if (icons.get(i).getWidth(null)!=sizes[i] || icons.get(i).getHeight(null)!=sizes[i])
                    throw new AssertionError("Wrong manager icon size");
            }
            Manager m=new Manager(args[0],args[1]);
            if (m.mods.getColumnCount()!=5 || !"Load Order".equals(m.mods.getColumnName(0))
                || !"Status".equals(m.mods.getColumnName(4))) throw new AssertionError("Unexpected columns");
            m.setSize(m.getPreferredSize());
            layout(m);
            if (!m.attached || m.rows.getRowCount()!=1 || m.buttons.containsKey("Toggle") || !m.mods.isCellEditable(0,m.mods.convertColumnIndexToView(0)))
                throw new AssertionError("Unexpected manager state");
            if (!m.buttons.get("Import").isEnabled() ||
                m.buttons.get("Import").getParent()==m.buttons.get("Folder").getParent() ||
                m.buttons.containsKey("Safe") || m.buttons.get("EnableAll").isEnabled() ||
                !m.buttons.get("DisableAll").isEnabled() ||
                m.buttons.get("Import").getParent()==m.buttons.get("Disable").getParent())
                throw new AssertionError("Action groups");
            if (args.length==4 && args[3].equals("fixture")) {
                java.nio.file.Path loader=m.root.resolve("aml-loader.jar");
                String agent="\"-javaagent:"+loader.toString().toUpperCase(java.util.Locale.ROOT).replace("\\","\\\\")+"\"";
                String config="{\"vmArgs\":[\"-Xmx4G\","+agent+"]}";
                if (!Manager.configured(config,loader) ||
                    Manager.configured(config.replace("JAR","JAR.old"),loader) ||
                    Manager.configured("{\"vmArgs\":[],\"other\":"+agent+"}",loader))
                    throw new AssertionError("Windows agent path detection");
                java.nio.file.Path report=m.root.resolve("last-load.properties");
                try {
                    if (!m.count.getText().endsWith("(\u2014)")) throw new AssertionError("No previous run");
                    java.nio.file.Files.write(report,"failure.broken=failed\n".getBytes("UTF-8"));
                    m.refresh();
                    if (!m.count.getText().endsWith("(0)")) throw new AssertionError("Zero loaded");
                    java.nio.file.Files.write(report,"order.hello=1\nfailure.broken=failed\n".getBytes("UTF-8"));
                    m.refresh();
                    if (!m.count.getText().endsWith("(1)")) throw new AssertionError("One loaded");
                    java.nio.file.Files.delete(report);
                } catch (java.io.IOException e) { throw new RuntimeException(e); }
                for (String action:new String[]{"Off","On"}) {
                    if (!m.mods.editCellAt(0,m.mods.convertColumnIndexToView(0))) throw new AssertionError("Checkbox unavailable");
                    ((JCheckBox)m.mods.getEditorComponent()).doClick();
                    if (!(action.equals("On")?"1":"-").equals(m.rows.getValueAt(0,4)))
                        throw new AssertionError("Order stale after toggle");
                    if (m.root.resolve("mods/hello.jar").toFile().exists()!=action.equals("On"))
                        throw new AssertionError("Checkbox did not persist");
                    layout(m);
                    if (!m.output.getText().contains("next launch") || m.output.getCaretPosition()!=0 ||
                        m.mods.getSelectedRow()!=0 || m.messages.getViewport().getViewPosition().y!=0 ||
                        !m.rows.getValueAt(0,0).equals(action.equals("On")))
                        throw new AssertionError(m.output.getText());
                }
            }
            snapshot(m,args[2]);
            if (m.list.getVerticalScrollBar().isVisible()) throw new AssertionError("Unexpected scroll");
            m.setSize(m.getMinimumSize());
            m.selection();
            layout(m);
            if (m.buttons.get("DisableAll").getY()!=m.buttons.get("Import").getY() ||
                m.buttons.get("DisableAll").getX()<=m.buttons.get("Auto").getX())
                throw new AssertionError("Bulk controls wrapped");
            m.feedback("Drag rows to change load order. Dependencies load first.\n");
            snapshot(m,args[2]+".min.png");
            if (m.buttons.get("Up").isEnabled() ||
                m.output.getCaretPosition()!=0 || m.messages.getViewport().getViewPosition().y!=0 ||
                m.messages.getViewport().getHeight()<m.output.getPreferredSize().height)
                throw new AssertionError("Feedback clipped");
            if (args.length==4 && args[3].equals("fixture")) {
                fixture(m,"addon","hello");
                fixture(m,"blocked","absent");
                fixture(m,"zoom","");
                m.refresh();
                if (!m.modIds.toString().equals("[hello, addon, zoom, blocked]")) throw new AssertionError(m.modIds);
                if (m.moveMod(1,0) || !m.output.getText().contains("depends on hello"))
                    throw new AssertionError("Dependency guard");
                if (!m.dropRow(2,0) || !"zoom".equals(m.modIds.get(0))) throw new AssertionError("Drop");
                m.run("Down");
                if (!"zoom".equals(m.modIds.get(1))) throw new AssertionError("Move down");
                m.run("Bottom");
                m.run("Up");
                m.run("Top");
                m.refresh();
                if (!"zoom".equals(m.modIds.get(0))) throw new AssertionError("Order not saved");
                m.rows.setValueAt(false,1,0);
                if (m.activeCount()!=1) throw new AssertionError("Dependent still numbered");
                m.rows.setValueAt(true,m.modIds.indexOf("hello"),0);
                if (!m.modIds.toString().equals("[zoom, hello, addon, blocked]")) throw new AssertionError("Enable order");
                File collision=m.root.resolve("mods/hello.jar.off").toFile();
                try {
                    if (!collision.createNewFile()) throw new AssertionError("Unexpected file");
                    m.buttons.get("DisableAll").doClick();
                    for (String id:new String[]{"zoom","hello","addon","blocked"})
                        if (!m.root.resolve("mods/"+id+".jar").toFile().isFile()) throw new AssertionError("Partial disable");
                    if (collision.length()!=0) throw new AssertionError("Overwritten JAR");
                } catch (java.io.IOException failure) { throw new RuntimeException(failure); }
                if (!collision.delete()) throw new AssertionError("Fixture cleanup");
                m.refresh();
                m.buttons.get("DisableAll").doClick();
                if (m.activeCount()!=0 || m.buttons.get("DisableAll").isEnabled() ||
                        !m.buttons.get("EnableAll").isEnabled()) throw new AssertionError("Disable all");
                for (String name:m.names) if (!m.root.resolve("mods/"+name+".off").toFile().isFile())
                    throw new AssertionError("Enabled file remained");
                m.buttons.get("EnableAll").doClick();
                if (m.buttons.get("EnableAll").isEnabled() || m.activeCount()!=3 ||
                        !m.modIds.toString().equals("[zoom, hello, addon, blocked]"))
                    throw new AssertionError("Bulk enable ignored order or requirements");
                m.rows.setValueAt(false,0,0);
                if (!m.buttons.get("EnableAll").isEnabled() || !m.buttons.get("DisableAll").isEnabled())
                    throw new AssertionError("Mixed state");
                m.buttons.get("EnableAll").doClick();
                JButton automatic=m.buttons.get("Auto");
                if (!"Automatic Order".equals(automatic.getText())) throw new AssertionError("Order label");
                m.confirmAutomaticOrder=()->false;
                automatic.doClick();
                m.refresh();
                if (!automatic.isEnabled() || !"zoom".equals(m.modIds.get(0)))
                    throw new AssertionError("Cancel lost custom order");
                m.confirmAutomaticOrder=()->true;
                automatic.doClick();
                if (automatic.isEnabled() || m.activeCount()!=3) throw new AssertionError("Automatic state");
                if (m.root.resolve("load-order.txt").toFile().exists() || !"hello".equals(m.modIds.get(0)))
                    throw new AssertionError("Reset failed");
                m.refresh();
            }
            for (int i=m.rows.getRowCount();i<=16;i++) {
                m.names.add("fixture"+i+".jar");
                m.modIds.add("fixture"+i);
                String detail=i==4?"Last overlap: fixture1":i==5?"Missing or blocked: library":
                    i==6?"Declared conflict: fixture7":i==7?"Declared conflict: fixture6":i>=8?"Disabled":"Ready";
                m.rows.addRow(new Object[]{i<8,"Example mod "+i,"1.0."+i,
                    "Synthetic preview",i<5?Integer.toString(i+1):"-",detail});
            }
            m.setSize(1000,536);
            m.updateControls();
            m.select(2);
            m.list.getViewport().setViewPosition(new Point());
            m.feedback("Drag rows to change load order. Dependencies load first.");
            snapshot(m,args[2]+".many.png");
            if (!m.list.getVerticalScrollBar().isVisible() || m.list.getHorizontalScrollBar().isVisible() ||
                m.getWidth()!=1000 || m.mods.getSelectedRow()!=2) throw new AssertionError("Layout regression");
            m.select(16);
            if (m.list.getViewport().getViewPosition().y==0) throw new AssertionError("Selection did not scroll");
            m.feedback("A diagnostic line\nAnother message\nA final line");
            layout(m);
            if (args.length<4 && !m.messages.getVerticalScrollBar().isVisible()) throw new AssertionError("No diagnostic scroll");
        });
    }
}
