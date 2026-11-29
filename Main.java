package com.pathfinder;

import com.pathfinder.dao.*;
import com.pathfinder.database.DBConnection;
import com.pathfinder.model.*;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import java.awt.*;
import java.sql.SQLException;
import javax.swing.table.DefaultTableModel;
import java.util.*;
import java.util.List;

public class Main {
    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> {
            try {
                UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName());
            } catch (Exception ignored) {
            }
            try {
                DBConnection.getConnection().close();
                new Startup().show();
            } catch (Exception ex) {
                JOptionPane.showMessageDialog(null, "Database connection failed.\n" + ex.getMessage() + "\n\nCheck config/app.properties and import database/pathfinder.sql.", "PathFinder setup", JOptionPane.ERROR_MESSAGE);
            }
        });
    }
}

final class Startup {
    private final AuthDAO auth = new AuthDAO();

    void show() {
        try {
            if (!auth.adminExists()) {
                new FirstAdminFrame(auth).setVisible(true);
                return;
            }
        } catch (SQLException e) {
            JOptionPane.showMessageDialog(null, e.getMessage());
            return;
        }
        new LoginFrame(auth).setVisible(true);
    }
}

class FirstAdminFrame extends JFrame {
    FirstAdminFrame(AuthDAO auth) {
        setTitle("PathFinder | First-run Admin Setup");
        setDefaultCloseOperation(EXIT_ON_CLOSE);
        setSize(470, 340);
        setLocationRelativeTo(null);
        JPanel form = formPanel();
        JTextField name = new JTextField(22), email = new JTextField(22);
        JPasswordField pass = new JPasswordField(22), confirm = new JPasswordField(22);
        addRow(form, "Admin name", name, 0);
        addRow(form, "Admin email", email, 1);
        addRow(form, "Password (10+)", pass, 2);
        addRow(form, "Confirm password", confirm, 3);
        JButton create = new JButton("Create Admin & Continue");
        create.addActionListener(e -> {
            if (!Arrays.equals(pass.getPassword(), confirm.getPassword())) {
                msg("Passwords do not match.");
                return;
            }
            try {
                auth.createFirstAdmin(name.getText(), email.getText(), new String(pass.getPassword()));
                msg("Admin account created. Please log in.");
                new LoginFrame(auth).setVisible(true);
                dispose();
            } catch (Exception ex) {
                msg("Setup failed: " + ex.getMessage());
            }
        });
        form.add(create, constraints(0, 4, 2));
        add(form);
        setVisible(true);
    }

    static JPanel formPanel() {
        JPanel p = new JPanel(new GridBagLayout());
        p.setBorder(new EmptyBorder(22, 28, 22, 28));
        return p;
    }

    static GridBagConstraints constraints(int x, int y, int w) {
        GridBagConstraints g = new GridBagConstraints();
        g.gridx = x;
        g.gridy = y;
        g.gridwidth = w;
        g.insets = new Insets(7, 7, 7, 7);
        g.fill = GridBagConstraints.HORIZONTAL;
        g.weightx = x == 1 ? 1 : 0;
        return g;
    }

    static void addRow(JPanel p, String label, JComponent field, int y) {
        p.add(new JLabel(label), constraints(0, y, 1));
        p.add(field, constraints(1, y, 1));
    }

    void msg(String s) {
        JOptionPane.showMessageDialog(this, s);
    }
}

class LoginFrame extends JFrame {
    private final AuthDAO auth;
    private final JTextField email = new JTextField(24);
    private final JPasswordField password = new JPasswordField(24);

    LoginFrame(AuthDAO auth) {
        this.auth = auth;
        setTitle("PathFinder | Login");
        setDefaultCloseOperation(EXIT_ON_CLOSE);
        setSize(440, 280);
        setLocationRelativeTo(null);
        JPanel p = FirstAdminFrame.formPanel();
        p.add(new JLabel("Email"), FirstAdminFrame.constraints(0, 0, 1));
        p.add(email, FirstAdminFrame.constraints(1, 0, 1));
        p.add(new JLabel("Password"), FirstAdminFrame.constraints(0, 1, 1));
        p.add(password, FirstAdminFrame.constraints(1, 1, 1));
        JButton login = new JButton("Login"), register = new JButton("Create Student Account"), forgot = new JButton("Forgot Password?");
        p.add(login, FirstAdminFrame.constraints(0, 2, 2));
        p.add(register, FirstAdminFrame.constraints(0, 3, 2));
        p.add(forgot, FirstAdminFrame.constraints(0, 4, 2));
        add(p);
        login.addActionListener(e -> doLogin());
        register.addActionListener(e -> register());
        forgot.addActionListener(e -> forgotPassword());
        password.addActionListener(e -> doLogin());
    }

    private void doLogin() {
        try {
            User u = auth.login(email.getText(), new String(password.getPassword()));
            if (u == null) {
                msg("Invalid credentials or account inactive.");
                return;
            }
            new DashboardFrame(u, auth).setVisible(true);
            dispose();
        } catch (Exception e) {
            msg("Login failed: " + e.getMessage());
        }
    }

    private void forgotPassword() {
        JTextField mail = new JTextField(email.getText()), otp = new JTextField(), np = new JPasswordField();
        Object[] first = {"Registered student email", mail};
        if (JOptionPane.showConfirmDialog(this, first, "Request password reset OTP", JOptionPane.OK_CANCEL_OPTION) != JOptionPane.OK_OPTION)
            return;
        try {
            auth.requestPasswordReset(mail.getText());
        } catch (Exception ex) {
            msg(ex.getMessage());
            return;
        }
        Object[] second = {"6-digit OTP", otp, "New password (8+ characters)", np};
        if (JOptionPane.showConfirmDialog(this, second, "Reset password", JOptionPane.OK_CANCEL_OPTION) == JOptionPane.OK_OPTION)
            try {
                auth.resetPassword(mail.getText(), otp.getText(), new String(((JPasswordField) np).getPassword()));
                msg("Password reset successful. You can now log in.");
                email.setText(mail.getText());
            } catch (Exception ex) {
                msg("Reset failed: " + ex.getMessage());
            }
    }

    private void register() {
        JTextField n = new JTextField(), m = new JTextField();
        JPasswordField p = new JPasswordField();
        Object[] f = {"Full name", n, "Email", m, "Password (8+ characters)", p};
        if (JOptionPane.showConfirmDialog(this, f, "Student registration", JOptionPane.OK_CANCEL_OPTION) == JOptionPane.OK_OPTION)
            try {
                auth.registerStudent(n.getText(), m.getText(), new String(p.getPassword()));
                msg("Student account created. Log in now.");
            } catch (Exception ex) {
                msg("Registration failed: " + ex.getMessage());
            }
    }

    private void msg(String s) {
        JOptionPane.showMessageDialog(this, s);
    }
}

class DashboardFrame extends JFrame {
    private final User user;
    private final AuthDAO auth;
    private final AdminDAO adminDAO = new AdminDAO();
    private final ProfileDAO profileDAO = new ProfileDAO();
    private final com.pathfinder.dao.AssessmentDAO assessmentDAO = new com.pathfinder.dao.AssessmentDAO();
    private final com.pathfinder.dao.RecommendationDAO recommendationDAO = new com.pathfinder.dao.RecommendationDAO();
    private final RoadmapDAO roadmapDAO = new RoadmapDAO();
    private final ResourceDAO resourceDAO = new ResourceDAO();
    private final com.pathfinder.dao.CareerDAO careerDAO = new com.pathfinder.dao.CareerDAO();

    DashboardFrame(User user, AuthDAO auth) {
        this.user = user;
        this.auth = auth;
        setTitle("PathFinder | " + user.dashboardTitle());
        setDefaultCloseOperation(DO_NOTHING_ON_CLOSE);
        setMinimumSize(new Dimension(850, 600));
        setSize(1050, 720);
        setLocationRelativeTo(null);
        addWindowListener(new java.awt.event.WindowAdapter() {
            @Override
            public void windowClosing(java.awt.event.WindowEvent e) {
                logout();
            }
        });
        JTabbedPane tabs = new JTabbedPane();
        tabs.addTab("Overview", user instanceof Admin ? adminOverview() : studentOverview());
        if (user instanceof Admin) {
            tabs.addTab("Analytics & Export", adminAnalytics());
            tabs.addTab("Students", studentManagement());
            tabs.addTab("Catalogues", adminCatalogues());
            tabs.addTab("Careers", adminCareers());
            tabs.addTab("Suggestions", suggestions());
            tabs.addTab("Learning Resources", adminResources());
            tabs.addTab("Roadmap Templates", adminRoadmaps());
            tabs.addTab("Question Bank", adminQuestionBank());
            tabs.addTab("Notifications", notificationsPanel());
            tabs.addTab("Notification Controls", notificationControlsPanel());
            tabs.addTab("Audit Log", auditLogPanel());
            tabs.addTab("Database Backup", databaseBackupPanel());
        } else {
            tabs.addTab("My Profile", profileEditor());
            tabs.addTab("Account Settings", accountSettingsPanel());
            tabs.addTab("Assessment", assessmentPanel());
            tabs.addTab("Recommendations", recommendationPanel());
            tabs.addTab("My Roadmap", roadmapPanel());
            tabs.addTab("Learning Resources", studentResources());
            tabs.addTab("Notifications", notificationsPanel());
        }
        add(tabs);
    }

    private JPanel studentOverview() {
        JPanel p = new JPanel(new BorderLayout(12, 12));
        p.setBorder(new EmptyBorder(25, 25, 25, 25));
        JLabel title = new JLabel("Welcome, " + user.getName());
        title.setFont(title.getFont().deriveFont(Font.BOLD, 25f));
        p.add(title, BorderLayout.NORTH);
        JTextArea info = new JTextArea("PATHFINDER — Career & Skill Recommendation System\n\nYour workflow\n1. Complete your student profile.\n2. Take the career assessment.\n3. Generate your career recommendations manually.\n4. Review skill gaps and follow your learning roadmap.\n5. Track your progress.\n\nYour profile data is private to you and administrators.");
        info.setEditable(false);
        info.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 16));
        info.setBorder(new EmptyBorder(18, 5, 5, 5));
        p.add(info);
        return p;
    }

    private JPanel adminOverview() {
        JPanel p = new JPanel(new BorderLayout(12, 12));
        p.setBorder(new EmptyBorder(20, 20, 20, 20));
        JLabel h = new JLabel("Administration overview");
        h.setFont(h.getFont().deriveFont(Font.BOLD, 24f));
        p.add(h, BorderLayout.NORTH);
        JTextArea a = new JTextArea();
        a.setEditable(false);
        JButton refresh = new JButton("Refresh system statistics");
        refresh.addActionListener(e -> {
            try {
                StringBuilder b = new StringBuilder("SYSTEM COUNTS\n====================\n");
                for (var en : adminDAO.counts().entrySet())
                    b.append(String.format("%-28s %d%n", en.getKey(), en.getValue()));
                a.setText(b.toString());
            } catch (Exception ex) {
                error(ex);
            }
        });
        p.add(refresh, BorderLayout.CENTER);
        p.add(new JScrollPane(a), BorderLayout.SOUTH);
        refresh.doClick();
        return p;
    }

    private JPanel adminAnalytics() {
        JPanel p = new JPanel(new BorderLayout(10, 10));
        p.setBorder(new EmptyBorder(15, 15, 15, 15));
        javax.swing.table.DefaultTableModel m = new javax.swing.table.DefaultTableModel(new String[]{"Metric", "Value"}, 0) {
            public boolean isCellEditable(int r, int c) {
                return false;
            }
        };
        JTable table = new JTable(m);
        org.jfree.data.category.DefaultCategoryDataset chartData = new org.jfree.data.category.DefaultCategoryDataset();
        org.jfree.chart.JFreeChart monthlyChart = org.jfree.chart.ChartFactory.createBarChart("Assessment Attempts — Last Six Months", "Month", "Attempts", chartData, org.jfree.chart.plot.PlotOrientation.VERTICAL, false, true, false);
        org.jfree.chart.ChartPanel chart = new org.jfree.chart.ChartPanel(monthlyChart);
        chart.setPreferredSize(new Dimension(600, 260));
        JButton refresh = new JButton("Refresh Analytics"), excel = new JButton("Export Excel (.xlsx)"), pdf = new JButton("Export PDF");
        refresh.addActionListener(e -> {
            try {
                m.setRowCount(0);
                for (String[] r : adminDAO.analyticsSummary()) m.addRow(r);
                chartData.clear();
                for (String[] a : adminDAO.analyticsMonthlyAttempts())
                    chartData.addValue(Integer.parseInt(a[1]), "Attempts", a[0]);
            } catch (Exception ex) {
                error(ex);
            }
        });
        excel.addActionListener(e -> {
            JFileChooser fc = new JFileChooser();
            fc.setSelectedFile(new java.io.File("PathFinder_Analytics.xlsx"));
            if (fc.showSaveDialog(this) == JFileChooser.APPROVE_OPTION)
                try (org.apache.poi.xssf.usermodel.XSSFWorkbook wb = new org.apache.poi.xssf.usermodel.XSSFWorkbook()) {
                    var sh = wb.createSheet("Analytics");
                    var head = sh.createRow(0);
                    head.createCell(0).setCellValue("Metric");
                    head.createCell(1).setCellValue("Value");
                    for (int i = 0; i < m.getRowCount(); i++) {
                        var row = sh.createRow(i + 1);
                        row.createCell(0).setCellValue(m.getValueAt(i, 0).toString());
                        row.createCell(1).setCellValue(m.getValueAt(i, 1).toString());
                    }
                    sh.autoSizeColumn(0);
                    sh.autoSizeColumn(1);
                    try (var out = new java.io.FileOutputStream(fc.getSelectedFile())) {
                        wb.write(out);
                    }
                    msg("Excel report exported.");
                } catch (Exception ex) {
                    error(ex);
                }
        });
        pdf.addActionListener(e -> {
            JFileChooser fc = new JFileChooser();
            fc.setSelectedFile(new java.io.File("PathFinder_Analytics.pdf"));
            if (fc.showSaveDialog(this) == JFileChooser.APPROVE_OPTION) try {
                writeSimplePdf(fc.getSelectedFile(), m);
                msg("PDF report exported.");
            } catch (Exception ex) {
                error(ex);
            }
        });
        JPanel actions = new JPanel(new FlowLayout(FlowLayout.LEFT));
        actions.add(refresh);
        actions.add(excel);
        actions.add(pdf);
        JPanel top = new JPanel(new BorderLayout());
        top.add(actions, BorderLayout.NORTH);
        top.add(new JScrollPane(table), BorderLayout.CENTER);
        p.add(top, BorderLayout.WEST);
        p.add(chart, BorderLayout.CENTER);
        refresh.doClick();
        return p;
    }

    private void writeSimplePdf(java.io.File file, javax.swing.table.TableModel model) throws java.io.IOException {
        StringBuilder content = new StringBuilder("BT /F1 12 Tf 50 790 Td (PathFinder Analytics Report) Tj 0 -24 Td ");
        for (int i = 0; i < model.getRowCount(); i++) {
            String t = (model.getValueAt(i, 0) + ": " + model.getValueAt(i, 1)).replace("\\", "\\\\").replace("(", "\\(").replace(")", "\\)");
            content.append("(").append(t).append(") Tj 0 -18 Td ");
        }
        content.append("ET");
        byte[] stream = content.toString().getBytes(java.nio.charset.StandardCharsets.US_ASCII);
        java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
        java.util.List<Integer> off = new ArrayList<>();
        java.util.function.Consumer<String> write = x -> {
            try {
                out.write(x.getBytes(java.nio.charset.StandardCharsets.US_ASCII));
            } catch (java.io.IOException ex) {
                throw new RuntimeException(ex);
            }
        };
        write.accept("%PDF-1.4\n");
        String[] objs = {"1 0 obj << /Type /Catalog /Pages 2 0 R >> endobj\n", "2 0 obj << /Type /Pages /Kids [3 0 R] /Count 1 >> endobj\n", "3 0 obj << /Type /Page /Parent 2 0 R /MediaBox [0 0 612 842] /Resources << /Font << /F1 4 0 R >> >> /Contents 5 0 R >> endobj\n", "4 0 obj << /Type /Font /Subtype /Type1 /BaseFont /Helvetica >> endobj\n"};
        for (String obj : objs) {
            off.add(out.size());
            write.accept(obj);
        }
        off.add(out.size());
        write.accept("5 0 obj << /Length " + stream.length + " >> stream\n");
        out.write(stream);
        write.accept("\nendstream\nendobj\n");
        int xref = out.size();
        write.accept("xref\n0 6\n0000000000 65535 f \n");
        for (int v : off) write.accept(String.format(java.util.Locale.ROOT, "%010d 00000 n \n", v));
        write.accept("trailer << /Size 6 /Root 1 0 R >>\nstartxref\n" + xref + "\n%%EOF");
        try (var fos = new java.io.FileOutputStream(file)) {
            out.writeTo(fos);
        }
    }

    private JPanel adminCatalogues() {
        JTabbedPane tabs = new JTabbedPane();
        for (String kind : new String[]{"Skills", "Interests", "Career Categories", "Assessment Categories"})
            tabs.addTab(kind, cataloguePanel(kind));
        return new JPanel(new BorderLayout()) {{
            add(tabs);
        }};
    }

    private JPanel adminCareers() {
        JPanel p = new JPanel(new BorderLayout(8, 8));
        javax.swing.table.DefaultTableModel model = new javax.swing.table.DefaultTableModel(new String[]{"ID", "Career", "Category", "Currency", "Salary Min", "Salary Max", "Status"}, 0) {
            public boolean isCellEditable(int r, int c) {
                return false;
            }
        };
        JTable table = new JTable(model);
        table.setAutoCreateRowSorter(true);
        JButton refresh = new JButton("Refresh"), add = new JButton("Add Career"), edit = new JButton("Edit Full Details"), toggle = new JButton("Activate / Deactivate"), skillWeights = new JButton("Manage Required Skills & Weights"), interestWeights = new JButton("Manage Interest Weights"), goalKeywords = new JButton("Manage Goal Keywords");
        Runnable load = () -> {
            try {
                model.setRowCount(0);
                for (String[] r : careerDAO.adminCareers()) model.addRow(r);
            } catch (Exception ex) {
                error(ex);
            }
        };
        refresh.addActionListener(e -> load.run());
        java.util.function.Consumer<Boolean> save = editing -> {
            int row = table.getSelectedRow();
            if (editing && row < 0) {
                msg("Select a career first.");
                return;
            }
            Long id = editing ? Long.parseLong(model.getValueAt(table.convertRowIndexToModel(row), 0).toString()) : null;
            try {
                String[] old = id == null ? new String[]{null, "", "", "", "", "ANY", "", "", "BDT", "", ""} : careerDAO.careerFull(id);
                List<String[]> cats = careerDAO.categories();
                javax.swing.JComboBox<String> category = new javax.swing.JComboBox<>();
                category.addItem("None");
                for (String[] c : cats) category.addItem(c[0] + " - " + c[1]);
                if (old[0] != null) for (int i = 1; i < category.getItemCount(); i++)
                    if (category.getItemAt(i).startsWith(old[0] + " - ")) category.setSelectedIndex(i);
                JTextField name = new JTextField(old[1], 28), min = new JTextField(old[6], 12), max = new JTextField(old[7], 12), currency = new JTextField(old[8], 5), outlook = new JTextField(old[9], 28);
                JTextArea desc = new JTextArea(old[2], 3, 28), resp = new JTextArea(old[3], 3, 28), education = new JTextArea(old[4], 3, 28), growth = new JTextArea(old[10], 3, 28);
                JComboBox<String> minimumEducation = new JComboBox<>(new String[]{"ANY", "SECONDARY", "HIGHER_SECONDARY", "DIPLOMA", "BACHELOR", "MASTER", "DOCTORATE"});
                minimumEducation.setSelectedItem(old[5]);
                JPanel form = new JPanel(new GridLayout(0, 2, 6, 6));
                form.add(new JLabel("Career name *"));
                form.add(name);
                form.add(new JLabel("Category"));
                form.add(category);
                form.add(new JLabel("Description *"));
                form.add(new JScrollPane(desc));
                form.add(new JLabel("Responsibilities"));
                form.add(new JScrollPane(resp));
                form.add(new JLabel("Education requirements (details)"));
                form.add(new JScrollPane(education));
                form.add(new JLabel("Minimum education level (structured)"));
                form.add(minimumEducation);
                form.add(new JLabel("Minimum salary"));
                form.add(min);
                form.add(new JLabel("Maximum salary"));
                form.add(max);
                form.add(new JLabel("Currency (e.g. BDT)"));
                form.add(currency);
                form.add(new JLabel("Job outlook"));
                form.add(outlook);
                form.add(new JLabel("Growth opportunities"));
                form.add(new JScrollPane(growth));
                if (JOptionPane.showConfirmDialog(this, new JScrollPane(form), editing ? "Edit Career Details" : "Add Career", JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE) != JOptionPane.OK_OPTION)
                    return;
                Long catId = null;
                String selected = (String) category.getSelectedItem();
                if (selected != null && !selected.equals("None"))
                    catId = Long.parseLong(selected.substring(0, selected.indexOf(" - ")));
                careerDAO.saveCareerFull(id, catId, name.getText(), desc.getText(), resp.getText(), education.getText(), min.getText(), max.getText(), currency.getText(), outlook.getText(), growth.getText(), minimumEducation.getSelectedItem().toString());
                load.run();
            } catch (Exception ex) {
                error(ex);
            }
        };
        add.addActionListener(e -> save.accept(false));
        edit.addActionListener(e -> save.accept(true));
        toggle.addActionListener(e -> {
            int row = table.getSelectedRow();
            if (row < 0) {
                msg("Select a career first.");
                return;
            }
            try {
                int mr = table.convertRowIndexToModel(row);
                careerDAO.setCareerActive(Long.parseLong(model.getValueAt(mr, 0).toString()), !"ACTIVE".equals(model.getValueAt(mr, 6)));
                load.run();
            } catch (Exception ex) {
                error(ex);
            }
        });
        java.util.function.Consumer<Boolean> mapping = skills -> {
            int row = table.getSelectedRow();
            if (row < 0) {
                msg("Select a career first.");
                return;
            }
            long careerId = Long.parseLong(model.getValueAt(table.convertRowIndexToModel(row), 0).toString());
            manageCareerMappings(careerId, skills);
        };
        skillWeights.addActionListener(e -> mapping.accept(true));
        interestWeights.addActionListener(e -> mapping.accept(false));
        goalKeywords.addActionListener(e -> {
            int row = table.getSelectedRow();
            if (row < 0) {
                msg("Select a career first.");
                return;
            }
            manageGoalKeywords(Long.parseLong(model.getValueAt(table.convertRowIndexToModel(row), 0).toString()));
        });
        JPanel top = new JPanel(new FlowLayout(FlowLayout.LEFT));
        for (JButton b : new JButton[]{refresh, add, edit, toggle, skillWeights, interestWeights, goalKeywords})
            top.add(b);
        p.add(top, BorderLayout.NORTH);
        p.add(new JScrollPane(table), BorderLayout.CENTER);
        load.run();
        return p;
    }

    private void manageGoalKeywords(long careerId) {
        try {
            javax.swing.DefaultListModel<String> lm = new javax.swing.DefaultListModel<>();
            JList<String> list = new JList<>(lm);
            Runnable reload = () -> {
                try {
                    lm.clear();
                    for (String[] a : careerDAO.goalKeywords(careerId)) lm.addElement(a[0]);
                } catch (Exception ex) {
                    error(ex);
                }
            };
            JButton add = new JButton("Add Goal Keyword"), remove = new JButton("Remove Selected");
            add.addActionListener(e -> {
                String value = JOptionPane.showInputDialog(this, "Keyword/phrase that represents a student's career goal:");
                if (value != null) try {
                    careerDAO.addGoalKeyword(careerId, value);
                    reload.run();
                } catch (Exception ex) {
                    error(ex);
                }
            });
            remove.addActionListener(e -> {
                String value = list.getSelectedValue();
                if (value == null) {
                    msg("Select a keyword first.");
                    return;
                }
                try {
                    careerDAO.removeGoalKeyword(careerId, value);
                    reload.run();
                } catch (Exception ex) {
                    error(ex);
                }
            });
            JPanel panel = new JPanel(new BorderLayout(6, 6));
            JPanel bar = new JPanel();
            bar.add(add);
            bar.add(remove);
            panel.add(bar, BorderLayout.NORTH);
            panel.add(new JScrollPane(list));
            reload.run();
            JOptionPane.showMessageDialog(this, panel, "Structured Career Goal Keywords", JOptionPane.PLAIN_MESSAGE);
        } catch (Exception ex) {
            error(ex);
        }
    }

    private void manageCareerMappings(long careerId, boolean skills) {
        try {
            javax.swing.table.DefaultTableModel m = new javax.swing.table.DefaultTableModel(skills ? new String[]{"ID", "Skill", "Required Level", "Importance Weight"} : new String[]{"ID", "Interest", "Importance Weight"}, 0) {
                public boolean isCellEditable(int r, int c) {
                    return false;
                }
            };
            JTable t = new JTable(m);
            Runnable reload = () -> {
                try {
                    m.setRowCount(0);
                    for (String[] a : careerDAO.mappings(careerId, skills)) {
                        if (skills) m.addRow(a);
                        else m.addRow(new String[]{a[0], a[1], a[3]});
                    }
                } catch (Exception ex) {
                    error(ex);
                }
            };
            JButton add = new JButton("Add / Update Mapping"), remove = new JButton("Remove Selected");
            add.addActionListener(e -> {
                try {
                    List<String[]> masters = careerDAO.availableMasters(skills);
                    if (masters.isEmpty()) {
                        msg("Create and activate the required master items first.");
                        return;
                    }
                    String[] labels = masters.stream().map(a -> a[0] + " - " + a[1]).toArray(String[]::new);
                    String choice = (String) JOptionPane.showInputDialog(this, skills ? "Select skill" : "Select interest", "Add mapping", JOptionPane.PLAIN_MESSAGE, null, labels, labels[0]);
                    if (choice == null) return;
                    long masterId = Long.parseLong(choice.substring(0, choice.indexOf(" - ")));
                    String level = "BEGINNER";
                    if (skills) {
                        String[] levels = {"BEGINNER", "INTERMEDIATE", "ADVANCED", "EXPERT"};
                        level = (String) JOptionPane.showInputDialog(this, "Required proficiency level", "Required Level", JOptionPane.QUESTION_MESSAGE, null, levels, levels[1]);
                        if (level == null) return;
                    }
                    String w = JOptionPane.showInputDialog(this, "Importance weight (greater than 0)", "1.00");
                    if (w == null) return;
                    careerDAO.addMapping(careerId, masterId, skills, level, Double.parseDouble(w));
                    reload.run();
                } catch (Exception ex) {
                    error(ex);
                }
            });
            remove.addActionListener(e -> {
                int r = t.getSelectedRow();
                if (r < 0) {
                    msg("Select a mapping first.");
                    return;
                }
                try {
                    careerDAO.removeMapping(careerId, Long.parseLong(m.getValueAt(r, 0).toString()), skills);
                    reload.run();
                } catch (Exception ex) {
                    error(ex);
                }
            });
            JPanel panel = new JPanel(new BorderLayout(6, 6));
            JPanel buttons = new JPanel(new FlowLayout(FlowLayout.LEFT));
            buttons.add(add);
            buttons.add(remove);
            panel.add(buttons, BorderLayout.NORTH);
            panel.add(new JScrollPane(t));
            reload.run();
            JOptionPane.showMessageDialog(this, panel, skills ? "Career Required Skills & Weights" : "Career Interest Weights", JOptionPane.PLAIN_MESSAGE);
        } catch (Exception ex) {
            error(ex);
        }
    }

    private JPanel cataloguePanel(String kind) {
        JPanel p = new JPanel(new BorderLayout(8, 8));
        javax.swing.table.DefaultTableModel model = new javax.swing.table.DefaultTableModel(new String[]{"ID", "Name", "Status"}, 0) {
            public boolean isCellEditable(int r, int c) {
                return false;
            }
        };
        JTable table = new JTable(model);
        JButton refresh = new JButton("Refresh"), add = new JButton("Add"), edit = new JButton("Edit Selected"), toggle = new JButton("Activate / Deactivate");
        Runnable load = () -> {
            try {
                model.setRowCount(0);
                for (String[] r : adminDAO.masterList(kind)) model.addRow(r);
            } catch (Exception ex) {
                error(ex);
            }
        };
        refresh.addActionListener(e -> load.run());
        java.util.function.Consumer<Boolean> save = editing -> {
            int row = table.getSelectedRow();
            Long id = editing && row >= 0 ? Long.parseLong(model.getValueAt(row, 0).toString()) : null;
            if (editing && id == null) {
                msg("Select a row first.");
                return;
            }
            String current = id == null ? "" : model.getValueAt(row, 1).toString();
            String name = JOptionPane.showInputDialog(this, "Name", current);
            if (name != null) try {
                adminDAO.saveMaster(kind, id, name);
                load.run();
            } catch (Exception ex) {
                error(ex);
            }
        };
        add.addActionListener(e -> save.accept(false));
        edit.addActionListener(e -> save.accept(true));
        toggle.addActionListener(e -> {
            int row = table.getSelectedRow();
            if (row < 0) {
                msg("Select a row first.");
                return;
            }
            try {
                adminDAO.setMasterActive(kind, Long.parseLong(model.getValueAt(row, 0).toString()), !"ACTIVE".equals(model.getValueAt(row, 2)));
                load.run();
            } catch (Exception ex) {
                error(ex);
            }
        });
        JPanel top = new JPanel(new FlowLayout(FlowLayout.LEFT));
        top.add(refresh);
        top.add(add);
        top.add(edit);
        top.add(toggle);
        p.add(top, BorderLayout.NORTH);
        p.add(new JScrollPane(table));
        load.run();
        return p;
    }

    private JPanel studentManagement() {
        JPanel p = new JPanel(new BorderLayout(8, 8));
        String[] cols = {"ID", "Name", "Email", "Status", "Education", "Created"};
        javax.swing.table.DefaultTableModel model = new javax.swing.table.DefaultTableModel(cols, 0) {
            public boolean isCellEditable(int r, int c) {
                return false;
            }
        };
        JTable table = new JTable(model);
        JButton refresh = new JButton("Refresh"), toggle = new JButton("Activate / Deactivate selected");
        refresh.addActionListener(e -> {
            try {
                model.setRowCount(0);
                for (String[] row : adminDAO.students()) model.addRow(row);
            } catch (Exception ex) {
                error(ex);
            }
        });
        toggle.addActionListener(e -> {
            int row = table.getSelectedRow();
            if (row < 0) {
                msg("Select a student first.");
                return;
            }
            try {
                long id = Long.parseLong(model.getValueAt(row, 0).toString());
                boolean active = !"ACTIVE".equals(model.getValueAt(row, 3));
                adminDAO.setStudentStatus(id, active);
                refresh.doClick();
            } catch (Exception ex) {
                error(ex);
            }
        });
        JPanel top = new JPanel(new FlowLayout(FlowLayout.LEFT));
        top.add(refresh);
        top.add(toggle);
        p.add(top, BorderLayout.NORTH);
        p.add(new JScrollPane(table));
        refresh.doClick();
        return p;
    }

    private JPanel suggestions() {
        JPanel p = new JPanel(new BorderLayout(8, 8));
        String[] cols = {"ID", "Suggested by", "Type", "Name", "Date"};
        javax.swing.table.DefaultTableModel model = new javax.swing.table.DefaultTableModel(cols, 0) {
            public boolean isCellEditable(int r, int c) {
                return false;
            }
        };
        JTable table = new JTable(model);
        JButton refresh = new JButton("Refresh"), approve = new JButton("Approve"), reject = new JButton("Reject");
        refresh.addActionListener(e -> {
            try {
                model.setRowCount(0);
                for (String[] r : adminDAO.pendingSuggestions()) model.addRow(r);
            } catch (Exception ex) {
                error(ex);
            }
        });
        java.util.function.Consumer<Boolean> review = ok -> {
            int row = table.getSelectedRow();
            if (row < 0) {
                msg("Select a suggestion.");
                return;
            }
            try {
                adminDAO.reviewSuggestion(Long.parseLong(model.getValueAt(row, 0).toString()), user.getId(), ok);
                refresh.doClick();
            } catch (Exception ex) {
                error(ex);
            }
        };
        approve.addActionListener(e -> review.accept(true));
        reject.addActionListener(e -> review.accept(false));
        JPanel top = new JPanel(new FlowLayout(FlowLayout.LEFT));
        top.add(refresh);
        top.add(approve);
        top.add(reject);
        p.add(top, BorderLayout.NORTH);
        p.add(new JScrollPane(table));
        refresh.doClick();
        return p;
    }

    private JPanel profileEditor() {
        JPanel panel = new JPanel(new BorderLayout(10, 10));
        panel.setBorder(new EmptyBorder(18, 18, 18, 18));
        JPanel fields = new JPanel(new GridLayout(0, 2, 8, 5));
        fields.setPreferredSize(new Dimension(900, 280));
        String[] educationOptions = {"Not specified", "Secondary (SSC)", "Higher Secondary (HSC)", "Diploma", "Bachelor", "Master", "Doctorate"};
        Map<String, String> educationValues = new LinkedHashMap<>();
        educationValues.put("Not specified", "");
        educationValues.put("Secondary (SSC)", "SECONDARY");
        educationValues.put("Higher Secondary (HSC)", "HIGHER_SECONDARY");
        educationValues.put("Diploma", "DIPLOMA");
        educationValues.put("Bachelor", "BACHELOR");
        educationValues.put("Master", "MASTER");
        educationValues.put("Doctorate", "DOCTORATE");
        JComboBox<String> education = new JComboBox<>(educationOptions);

        JTextField department = new JTextField();
        JTextField institution = new JTextField();
        JTextField semester = new JTextField();
        JTextField goal = new JTextField();
        JTextField bio = new JTextField();

        Dimension inputSize = new Dimension(300, 32);

        education.setPreferredSize(inputSize);
        department.setPreferredSize(inputSize);
        institution.setPreferredSize(inputSize);
        semester.setPreferredSize(inputSize);
        goal.setPreferredSize(inputSize);
        bio.setPreferredSize(inputSize);
        fields.add(new JLabel("Education level"));
        fields.add(education);
        for (var en : List.of(Map.entry("Department", department), Map.entry("Institution", institution), Map.entry("Current semester", semester), Map.entry("Career goal", goal), Map.entry("Short bio", bio))) {
            fields.add(new JLabel(en.getKey()));
            fields.add(en.getValue());
        }

        JList<String> skills = new JList<>(), interests = new JList<>();
        skills.setSelectionMode(ListSelectionModel.MULTIPLE_INTERVAL_SELECTION);
        interests.setSelectionMode(ListSelectionModel.MULTIPLE_INTERVAL_SELECTION);
        JComboBox<String> targetCareerCategory = new JComboBox<>();
        Map<String, Long> targetCategoryIds = new LinkedHashMap<>();
        targetCareerCategory.addItem("No preference");
        targetCategoryIds.put("No preference", null);
        try {
            for (String[] category : profileDAO.careerCategories()) {
                String label = category[1] + " (ID " + category[0] + ")";
                targetCareerCategory.addItem(label);
                targetCategoryIds.put(label, Long.parseLong(category[0]));
            }
            List<String> skillNames = profileDAO.masterNames("skills"), interestNames = profileDAO.masterNames("interests");
            skills.setListData(skillNames.toArray(String[]::new));
            interests.setListData(interestNames.toArray(String[]::new));
            Set<String> chosenSkills = profileDAO.selectedNames(user.getId(), "skills"), chosenInterests = profileDAO.selectedNames(user.getId(), "interests");
            for (int i = 0; i < skillNames.size(); i++)
                if (chosenSkills.contains(skillNames.get(i))) skills.addSelectionInterval(i, i);
            for (int i = 0; i < interestNames.size(); i++)
                if (chosenInterests.contains(interestNames.get(i))) interests.addSelectionInterval(i, i);
            Map<String, String> saved = profileDAO.loadProfile(user.getId());
            department.setText(saved.getOrDefault("department", ""));
            institution.setText(saved.getOrDefault("institution", ""));
            semester.setText(saved.getOrDefault("current_semester", ""));
            goal.setText(saved.getOrDefault("career_goal", ""));
            bio.setText(saved.getOrDefault("short_bio", ""));
            String savedEducation = saved.getOrDefault("education_level", "");
            String normalized = savedEducation.toLowerCase(Locale.ROOT).replace('_', ' ').trim();
            if (normalized.contains("doctor") || normalized.contains("phd")) education.setSelectedItem("Doctorate");
            else if (normalized.contains("master") || normalized.contains("msc") || normalized.contains("mba"))
                education.setSelectedItem("Master");
            else if (normalized.contains("bachelor") || normalized.contains("undergraduate") || normalized.contains("honours") || normalized.equals("bsc"))
                education.setSelectedItem("Bachelor");
            else if (normalized.contains("diploma")) education.setSelectedItem("Diploma");
            else if (normalized.contains("higher secondary") || normalized.contains("hsc") || normalized.contains("college"))
                education.setSelectedItem("Higher Secondary (HSC)");
            else if (normalized.contains("secondary") || normalized.contains("ssc") || normalized.contains("school"))
                education.setSelectedItem("Secondary (SSC)");
            String selectedCategory = saved.getOrDefault("target_career_category_id", "");
            for (var entry : targetCategoryIds.entrySet())
                if (entry.getValue() != null && entry.getValue().toString().equals(selectedCategory))
                    targetCareerCategory.setSelectedItem(entry.getKey());
        } catch (Exception ex) {
            error(ex);
        }

        JLabel picturePreview = new JLabel("No profile picture", SwingConstants.CENTER);
        picturePreview.setPreferredSize(new Dimension(120, 120));
        picturePreview.setBorder(BorderFactory.createEtchedBorder());
        AccountDAO account = new AccountDAO();
        Runnable refreshPicture = () -> {
            try {
                String path = account.picture(user.getId());
                if (path == null || path.isBlank() || !java.nio.file.Files.isRegularFile(java.nio.file.Path.of(path))) {
                    picturePreview.setIcon(null);
                    picturePreview.setText("No profile picture");
                    return;
                }
                java.awt.image.BufferedImage image = javax.imageio.ImageIO.read(java.nio.file.Path.of(path).toFile());
                if (image == null) {
                    picturePreview.setIcon(null);
                    picturePreview.setText("Invalid image");
                    return;
                }
                Image scaled = image.getScaledInstance(110, 110, Image.SCALE_SMOOTH);
                picturePreview.setText("");
                picturePreview.setIcon(new ImageIcon(scaled));
            } catch (Exception ex) {
                picturePreview.setIcon(null);
                picturePreview.setText("Preview unavailable");
            }
        };
        refreshPicture.run();
        JButton choosePicture = new JButton("Choose / Update Picture"), removePicture = new JButton("Remove Picture");
        choosePicture.addActionListener(e -> {
            JFileChooser chooser = new JFileChooser();
            chooser.setFileFilter(new javax.swing.filechooser.FileNameExtensionFilter("Images (JPG, PNG)", "jpg", "jpeg", "png"));
            if (chooser.showOpenDialog(this) != JFileChooser.APPROVE_OPTION) return;
            java.nio.file.Path copied = null;
            try {
                java.nio.file.Path source = chooser.getSelectedFile().toPath();
                String fileName = source.getFileName().toString().toLowerCase(Locale.ROOT);
                if (!(fileName.endsWith(".jpg") || fileName.endsWith(".jpeg") || fileName.endsWith(".png")))
                    throw new IllegalArgumentException("Choose a JPG or PNG image.");
                long size = java.nio.file.Files.size(source);
                if (size == 0 || size > 5L * 1024 * 1024)
                    throw new IllegalArgumentException("Image must be between 1 byte and 5 MB.");
                java.awt.image.BufferedImage decoded = javax.imageio.ImageIO.read(source.toFile());
                if (decoded == null)
                    throw new IllegalArgumentException("The selected file is not a valid readable image.");
                if (decoded.getWidth() > 6000 || decoded.getHeight() > 6000)
                    throw new IllegalArgumentException("Image dimensions must not exceed 6000 × 6000 pixels.");
                java.nio.file.Path directory = java.nio.file.Path.of("uploads", "profile");
                java.nio.file.Files.createDirectories(directory);
                String extension = fileName.endsWith(".png") ? ".png" : ".jpg";
                copied = directory.resolve(user.getId() + "_" + System.currentTimeMillis() + extension);
                java.nio.file.Files.copy(source, copied);
                String previous = account.picture(user.getId());
                account.updatePicture(user.getId(), copied.toString());
                if (previous != null && !previous.isBlank()) try {
                    java.nio.file.Files.deleteIfExists(java.nio.file.Path.of(previous));
                } catch (Exception ignored) {
                }
                refreshPicture.run();
                msg("Profile picture updated.");
            } catch (Exception ex) {
                if (copied != null) try {
                    java.nio.file.Files.deleteIfExists(copied);
                } catch (Exception ignored) {
                }
                error(ex);
            }
        });
        removePicture.addActionListener(e -> {
            try {
                String previous = account.picture(user.getId());
                account.updatePicture(user.getId(), null);
                if (previous != null && !previous.isBlank()) try {
                    java.nio.file.Files.deleteIfExists(java.nio.file.Path.of(previous));
                } catch (Exception ignored) {
                }
                refreshPicture.run();
                msg("Profile picture removed. Default avatar will be used.");
            } catch (Exception ex) {
                error(ex);
            }
        });
        JPanel pictureControls = new JPanel(new FlowLayout(FlowLayout.LEFT));
        pictureControls.add(picturePreview);
        pictureControls.add(choosePicture);
        pictureControls.add(removePicture);
        fields.add(new JLabel("Target career category"));
        fields.add(targetCareerCategory);
        fields.add(new JLabel("Profile picture (local, JPG/PNG, max 5 MB)"));
        fields.add(pictureControls);

        JPanel lists = new JPanel(new GridLayout(1, 2, 10, 10));
        lists.add(wrap("Select skills", skills));
        lists.add(wrap("Select interests", interests));
        JButton save = new JButton("Save profile");
        save.addActionListener(e -> {
            try {
                Map<String, String> levels = new HashMap<>();
                for (String skill : skills.getSelectedValuesList()) {
                    String[] options = {"BEGINNER", "INTERMEDIATE", "ADVANCED", "EXPERT"};
                    String level = (String) JOptionPane.showInputDialog(this, "Your current level in " + skill + ":", "Skill proficiency", JOptionPane.QUESTION_MESSAGE, null, options, options[0]);
                    if (level == null) return;
                    levels.put(skill, level);
                }
                String educationValue = educationValues.getOrDefault((String) education.getSelectedItem(), "");
                profileDAO.saveBasicProfile(user.getId(), educationValue, department.getText(), institution.getText(), semester.getText(), goal.getText(), bio.getText(), targetCategoryIds.get(targetCareerCategory.getSelectedItem()), skills.getSelectedValuesList(), interests.getSelectedValuesList(), levels);
                msg("Profile saved.");
            } catch (Exception ex) {
                error(ex);
            }
        });
        panel.add(fields, BorderLayout.NORTH);
        panel.add(lists, BorderLayout.CENTER);
        panel.add(save, BorderLayout.SOUTH);
        return panel;
    }

    private JPanel accountSettingsPanel() {
        JPanel p = new JPanel(new GridLayout(0, 1, 8, 8));
        p.setBorder(new EmptyBorder(24, 30, 24, 30));
        AccountDAO dao = new AccountDAO();
        JLabel current = new JLabel();
        try {
            current.setText("Current email: " + dao.email(user.getId()));
        } catch (Exception ex) {
            error(ex);
        }
        JTextField newEmail = new JTextField(28);
        JPasswordField currentPassword = new JPasswordField(28);
        JTextField otp = new JTextField(12);
        JButton request = new JButton("Send email verification code"), verify = new JButton("Verify and change email"), delete = new JButton("Permanently delete my account");
        request.addActionListener(e -> {
            try {
                dao.requestEmailChange(user.getId(), newEmail.getText(), new String(currentPassword.getPassword()));
                msg("Verification code sent to the new email address. It expires in 5 minutes.");
            } catch (Exception ex) {
                error(ex);
            }
        });
        verify.addActionListener(e -> {
            try {
                dao.verifyEmailChange(user.getId(), otp.getText());
                current.setText("Current email: " + dao.email(user.getId()));
                msg("Email address updated. Please log in again using the new email.");
            } catch (Exception ex) {
                error(ex);
            }
        });
        delete.addActionListener(e -> {
            JPasswordField confirm = new JPasswordField();
            if (JOptionPane.showConfirmDialog(this, new Object[]{new JLabel("This permanently deletes your student account and personal data."), new JLabel("Enter your current password to confirm:"), confirm}, "Permanent account deletion", JOptionPane.OK_CANCEL_OPTION, JOptionPane.WARNING_MESSAGE) != JOptionPane.OK_OPTION)
                return;
            try {
                String imagePath = dao.picture(user.getId());
                dao.deleteStudent(user.getId(), new String(confirm.getPassword()));
                if (imagePath != null) try {
                    java.nio.file.Files.deleteIfExists(java.nio.file.Path.of(imagePath));
                } catch (Exception ignored) {
                }
                msg("Your account has been permanently deleted.");
                new LoginFrame(auth).setVisible(true);
                dispose();
            } catch (Exception ex) {
                error(ex);
            }
        });
        p.add(current);
        p.add(new JLabel("New email"));
        p.add(newEmail);
        p.add(new JLabel("Current password (required to request change)"));
        p.add(currentPassword);
        p.add(request);
        p.add(new JLabel("Verification code"));
        p.add(otp);
        p.add(verify);
        p.add(new JSeparator());
        p.add(delete);
        return p;
    }

    private JPanel auditLogPanel() {
        JPanel p = new JPanel(new BorderLayout(8, 8));
        String[] cols = {"ID", "User", "Activity", "Description", "Date"};
        javax.swing.table.DefaultTableModel m = new javax.swing.table.DefaultTableModel(cols, 0) {
            public boolean isCellEditable(int r, int c) {
                return false;
            }
        };
        JTable t = new JTable(m);
        JButton refresh = new JButton("Refresh"), export = new JButton("Export CSV");
        Runnable load = () -> {
            try {
                m.setRowCount(0);
                String q = "SELECT a.activity_id,COALESCE(u.email,'Deleted account'),a.activity_type,COALESCE(a.description,''),a.created_at FROM activity_logs a LEFT JOIN users u ON u.user_id=a.user_id ORDER BY a.created_at DESC LIMIT 2000";
                try (java.sql.Connection c = DBConnection.getConnection(); java.sql.Statement st = c.createStatement(); java.sql.ResultSet r = st.executeQuery(q)) {
                    while (r.next())
                        m.addRow(new Object[]{r.getLong(1), r.getString(2), r.getString(3), r.getString(4), r.getString(5)});
                }
            } catch (Exception ex) {
                error(ex);
            }
        };
        refresh.addActionListener(e -> load.run());
        export.addActionListener(e -> {
            JFileChooser fc = new JFileChooser();
            fc.setSelectedFile(new java.io.File("pathfinder-audit-log.csv"));
            if (fc.showSaveDialog(this) != JFileChooser.APPROVE_OPTION) return;
            try (java.io.PrintWriter w = new java.io.PrintWriter(java.nio.file.Files.newBufferedWriter(fc.getSelectedFile().toPath()))) {
                w.println("ID,User,Activity,Description,Date");
                for (int i = 0; i < m.getRowCount(); i++) {
                    for (int j = 0; j < m.getColumnCount(); j++) {
                        if (j > 0) w.print(',');
                        String v = String.valueOf(m.getValueAt(i, j)).replace("\"", "\"\"");
                        w.print("\"" + v + "\"");
                    }
                    w.println();
                }
                msg("Audit log exported.");
            } catch (Exception ex) {
                error(ex);
            }
        });
        JPanel top = new JPanel(new FlowLayout(FlowLayout.LEFT));
        top.add(refresh);
        top.add(export);
        p.add(top, BorderLayout.NORTH);
        p.add(new JScrollPane(t));
        load.run();
        return p;
    }

    private JPanel assessmentPanel() {
        JPanel p = new JPanel(new BorderLayout(10, 10));
        p.setBorder(new EmptyBorder(20, 20, 20, 20));
        JTextArea status = new JTextArea();
        status.setEditable(false);
        status.setLineWrap(true);
        status.setWrapStyleWord(true);
        Runnable refresh = () -> {
            try {
                status.setText(assessmentDAO.latestResult(user.getId()));
            } catch (Exception ex) {
                error(ex);
            }
        };
        refresh.run();
        JButton start = new JButton("Start Assessment (20 questions)"), categories = new JButton("Category Analysis"), review = new JButton("Review Latest Answers");
        start.addActionListener(e -> {
            try {
                List<com.pathfinder.model.AssessmentQuestion> qs = assessmentDAO.loadAssessment();
                if (qs.isEmpty()) {
                    msg("No active assessment questions are available. Ask Admin to add questions.");
                    return;
                }
                runNavigableAssessment(qs, refresh);
            } catch (Exception ex) {
                error(ex);
            }
        });
        categories.addActionListener(e -> {
            try {
                java.util.List<String[]> rows = assessmentDAO.categoryAnalysis(user.getId());
                if (rows.isEmpty()) {
                    msg("No category analysis available. Complete an assessment with categorized questions first.");
                    return;
                }
                javax.swing.table.DefaultTableModel m = new javax.swing.table.DefaultTableModel(new String[]{"Category", "Score", "Maximum", "Performance %"}, 0) {
                    public boolean isCellEditable(int r, int c) {
                        return false;
                    }
                };
                for (String[] row : rows) m.addRow(row);
                JTable t = new JTable(m);
                t.setAutoCreateRowSorter(true);
                JOptionPane.showMessageDialog(this, new JScrollPane(t), "Latest Assessment — Category Analysis", JOptionPane.INFORMATION_MESSAGE);
            } catch (Exception ex) {
                error(ex);
            }
        });
        review.addActionListener(e -> {
            try {
                java.util.List<String[]> rows = assessmentDAO.answerReview(user.getId());
                if (rows.isEmpty()) {
                    msg("No submitted answers available to review.");
                    return;
                }
                StringBuilder out = new StringBuilder();
                int n = 0;
                for (String[] row : rows) {
                    n++;
                    out.append("Q").append(n).append(": ").append(row[0]).append("\nYour answer: ").append(row[1]).append("\nCorrect answer: ").append(row[2]).append("\nResult: ").append(row[4]).append(" ( ").append(row[5]).append(" / ").append(row[6]).append(" )\nExplanation: ").append(row[3]).append("\n\n");
                }
                JTextArea area = new JTextArea(out.toString(), 24, 72);
                area.setEditable(false);
                area.setLineWrap(true);
                area.setWrapStyleWord(true);
                JOptionPane.showMessageDialog(this, new JScrollPane(area), "Latest Assessment — Answer Review", JOptionPane.INFORMATION_MESSAGE);
            } catch (Exception ex) {
                error(ex);
            }
        });
        JPanel actions = new JPanel(new FlowLayout(FlowLayout.LEFT));
        actions.add(start);
        actions.add(categories);
        actions.add(review);
        p.add(new JScrollPane(status), BorderLayout.CENTER);
        p.add(actions, BorderLayout.SOUTH);
        return p;
    }

    private void runNavigableAssessment(List<com.pathfinder.model.AssessmentQuestion> questions, Runnable refresh) {
        JDialog dialog = new JDialog(this, "PathFinder Assessment", true);
        dialog.setDefaultCloseOperation(WindowConstants.DO_NOTHING_ON_CLOSE);
        dialog.setSize(820, 600);
        dialog.setLocationRelativeTo(this);
        int count = questions.size();
        int[] current = {0};
        Map<Long, String> answers = new HashMap<>();
        Map<Long, ButtonGroup> groups = new HashMap<>();
        Map<Long, JComboBox<String>> ratings = new HashMap<>();
        JPanel cards = new JPanel(new CardLayout());
        JButton[] palette = new JButton[count];
        JPanel palettePanel = new JPanel(new GridLayout(0, 5, 5, 5));
        for (int i = 0; i < count; i++) {
            var q = questions.get(i);
            JPanel card = new JPanel(new BorderLayout(10, 10));
            card.setBorder(new EmptyBorder(18, 18, 18, 18));
            JLabel heading = new JLabel("Question " + (i + 1) + " of " + count + "   |   " + q.difficulty() + "   |   " + q.type());
            heading.setFont(heading.getFont().deriveFont(Font.BOLD, 16f));
            JTextArea prompt = new JTextArea(q.text());
            prompt.setEditable(false);
            prompt.setLineWrap(true);
            prompt.setWrapStyleWord(true);
            prompt.setFont(prompt.getFont().deriveFont(17f));
            prompt.setBorder(new EmptyBorder(14, 4, 14, 4));
            card.add(heading, BorderLayout.NORTH);
            card.add(prompt, BorderLayout.CENTER);
            JPanel answerPanel = new JPanel();
            answerPanel.setLayout(new BoxLayout(answerPanel, BoxLayout.Y_AXIS));
            if ("MCQ".equals(q.type())) {
                ButtonGroup group = new ButtonGroup();
                groups.put(q.id(), group);
                for (var option : q.options()) {
                    JRadioButton rb = new JRadioButton(option.text());
                    rb.setActionCommand(String.valueOf(option.id()));
                    rb.setFont(rb.getFont().deriveFont(15f));
                    answerPanel.add(rb);
                    group.add(rb);
                }
            } else {
                int min = q.ratingMin() == null ? 1 : q.ratingMin(), max = q.ratingMax() == null ? 5 : q.ratingMax();
                JComboBox<String> rating = new JComboBox<>();
                rating.addItem("Select rating");
                for (int value = min; value <= max; value++) rating.addItem(String.valueOf(value));
                ratings.put(q.id(), rating);
                answerPanel.add(new JLabel("Choose a rating (" + min + " to " + max + "):"));
                answerPanel.add(rating);
            }
            card.add(answerPanel, BorderLayout.SOUTH);
            cards.add(card, String.valueOf(i));
            JButton jump = new JButton(String.valueOf(i + 1));
            palette[i] = jump;
            palettePanel.add(jump);
        }
        JButton previous = new JButton("Previous"), next = new JButton("Next"), submit = new JButton("Submit Attempt"), cancel = new JButton("Cancel Attempt");
        JLabel position = new JLabel();
        Runnable show = () -> {
            ((CardLayout) cards.getLayout()).show(cards, String.valueOf(current[0]));
            position.setText("Question " + (current[0] + 1) + " / " + count);
            previous.setEnabled(current[0] > 0);
            next.setEnabled(current[0] < count - 1);
            for (int i = 0; i < count; i++)
                palette[i].setText((answers.containsKey(questions.get(i).id()) ? "✓ " : "") + String.valueOf(i + 1));
        };
        previous.addActionListener(e -> {
            captureAssessmentAnswer(questions.get(current[0]), groups, ratings, answers);
            current[0]--;
            show.run();
        });
        next.addActionListener(e -> {
            captureAssessmentAnswer(questions.get(current[0]), groups, ratings, answers);
            current[0]++;
            show.run();
        });
        for (int i = 0; i < count; i++) {
            final int idx = i;
            palette[i].addActionListener(e -> {
                captureAssessmentAnswer(questions.get(current[0]), groups, ratings, answers);
                current[0] = idx;
                show.run();
            });
        }
        submit.addActionListener(e -> {
            captureAssessmentAnswer(questions.get(current[0]), groups, ratings, answers);
            int missing = count - answers.size();
            if (missing > 0 && JOptionPane.showConfirmDialog(dialog, missing + " question(s) are unanswered. Submit anyway? Unanswered questions receive zero.", "Confirm submission", JOptionPane.YES_NO_OPTION) != JOptionPane.YES_OPTION)
                return;
            if (missing == 0 && JOptionPane.showConfirmDialog(dialog, "Submit this assessment attempt?", "Confirm submission", JOptionPane.YES_NO_OPTION) != JOptionPane.YES_OPTION)
                return;
            try {
                assessmentDAO.submit(user.getId(), questions, answers);
                NotificationDAO.create(user.getId(), "ASSESSMENT_COMPLETED", "Assessment completed", "Your assessment result has been saved successfully.");
                dialog.dispose();
                refresh.run();
                msg("Assessment submitted. Generate recommendations separately when ready.");
            } catch (Exception ex) {
                error(ex);
            }
        });
        cancel.addActionListener(e -> {
            if (JOptionPane.showConfirmDialog(dialog, "Cancel this attempt? Answers will not be saved.", "Cancel assessment", JOptionPane.YES_NO_OPTION) == JOptionPane.YES_OPTION)
                dialog.dispose();
        });
        JPanel north = new JPanel(new BorderLayout());
        north.add(new JLabel("Question Palette — click a number to navigate"), BorderLayout.NORTH);
        north.add(palettePanel, BorderLayout.CENTER);
        JPanel south = new JPanel(new BorderLayout());
        JPanel nav = new JPanel(new FlowLayout(FlowLayout.LEFT));
        nav.add(previous);
        nav.add(next);
        nav.add(position);
        JPanel actions = new JPanel(new FlowLayout(FlowLayout.RIGHT));
        actions.add(cancel);
        actions.add(submit);
        south.add(nav, BorderLayout.WEST);
        south.add(actions, BorderLayout.EAST);
        dialog.add(north, BorderLayout.NORTH);
        dialog.add(cards, BorderLayout.CENTER);
        dialog.add(south, BorderLayout.SOUTH);
        show.run();
        dialog.setVisible(true);
    }

    private void captureAssessmentAnswer(com.pathfinder.model.AssessmentQuestion q, Map<Long, ButtonGroup> groups, Map<Long, JComboBox<String>> ratings, Map<Long, String> answers) {
        if ("MCQ".equals(q.type())) {
            ButtonGroup group = groups.get(q.id());
            if (group != null && group.getSelection() != null)
                answers.put(q.id(), group.getSelection().getActionCommand());
        } else {
            JComboBox<String> rating = ratings.get(q.id());
            if (rating != null && rating.getSelectedIndex() > 0)
                answers.put(q.id(), rating.getSelectedItem().toString());
            else answers.remove(q.id());
        }
    }

    private JPanel recommendationPanel() {
        JPanel p = new JPanel(new BorderLayout(8, 8));
        String[] cols = {"Rank", "Career", "Match", "Skill", "Interest", "Assessment", "Education/Goal"};
        javax.swing.table.DefaultTableModel model = new javax.swing.table.DefaultTableModel(cols, 0) {
            public boolean isCellEditable(int r, int c) {
                return false;
            }
        };
        JTable table = new JTable(model);
        JLabel topThree = new JLabel("Top recommendations will appear here after generation.");
        topThree.setBorder(new EmptyBorder(8, 8, 8, 8));
        JButton generate = new JButton("Generate Recommendations Manually"), refresh = new JButton("Refresh Latest Results"), gaps = new JButton("View Skill Gap & Strengths");
        gaps.addActionListener(e -> {
            int row = table.getSelectedRow();
            if (row < 0) {
                msg("Select a recommended career first.");
                return;
            }
            try {
                String[] d = recommendationDAO.skillGapDetails(user.getId(), Integer.parseInt(model.getValueAt(row, 0).toString()));
                JTextArea detail = new JTextArea("CAREER: " + d[0] + "\n\nSTRENGTHS\n" + prettyJsonArray(d[1]) + "\n\nSKILL GAPS\n" + prettyJsonArray(d[2]), 20, 65);
                detail.setEditable(false);
                detail.setLineWrap(true);
                detail.setWrapStyleWord(true);
                JOptionPane.showMessageDialog(this, new JScrollPane(detail), "Skill Gap Analysis", JOptionPane.INFORMATION_MESSAGE);
            } catch (Exception ex) {
                error(ex);
            }
        });
        generate.addActionListener(e -> {
            try {
                recommendationDAO.generate(user.getId());
                NotificationDAO.create(user.getId(), "RECOMMENDATION_READY", "Career recommendations ready", "Your latest career recommendations have been generated.");
                refresh.doClick();
                msg("Recommendation session generated and saved to history.");
            } catch (Exception ex) {
                error(ex);
            }
        });
        refresh.addActionListener(e -> {
            try {
                model.setRowCount(0);
                for (String[] row : recommendationDAO.latest(user.getId())) model.addRow(row);
                StringBuilder best = new StringBuilder("TOP 3:  ");
                for (int i = 0; i < Math.min(3, model.getRowCount()); i++) {
                    if (i > 0) best.append("   |   ");
                    best.append("#").append(model.getValueAt(i, 0)).append(" ").append(model.getValueAt(i, 1)).append(" — ").append(model.getValueAt(i, 2));
                }
                topThree.setText(best.toString());
            } catch (Exception ex) {
                error(ex);
            }
        });
        JPanel top = new JPanel(new FlowLayout(FlowLayout.LEFT));
        top.add(generate);
        top.add(refresh);
        top.add(gaps);
        JPanel north = new JPanel(new BorderLayout());
        north.add(top, BorderLayout.NORTH);
        north.add(topThree, BorderLayout.SOUTH);
        p.add(north, BorderLayout.NORTH);
        p.add(new JScrollPane(table));
        refresh.doClick();
        return p;
    }

    private String prettyJsonArray(String raw) {
        if (raw == null || raw.isBlank() || raw.equals("[]")) return "None recorded.";
        return raw.replace("[", "").replace("]", "").replace("\",\"", "\n• ").replace("\"", "").replace(",", "\n• ").trim();
    }

    private JPanel careerExplorerPanel() {
        JPanel p = new JPanel(new BorderLayout(10, 10));
        p.setBorder(new EmptyBorder(12, 12, 12, 12));
        javax.swing.table.DefaultTableModel model = new javax.swing.table.DefaultTableModel(new String[]{"ID", "Career", "Description"}, 0) {
            public boolean isCellEditable(int r, int c) {
                return false;
            }
        };
        JTable table = new JTable(model);
        table.setSelectionMode(ListSelectionModel.MULTIPLE_INTERVAL_SELECTION);
        JTextArea details = new JTextArea("Select a career to inspect its details.");
        details.setEditable(false);
        details.setLineWrap(true);
        details.setWrapStyleWord(true);
        JButton refresh = new JButton("Refresh Careers"), view = new JButton("View Details"), save = new JButton("Save to Shortlist"), remove = new JButton("Remove from Shortlist"), compare = new JButton("Compare Selected (max 2)"), showSaved = new JButton("Show My Shortlist");
        Runnable load = () -> {
            try {
                model.setRowCount(0);
                for (String[] a : careerDAO.activeCareers()) model.addRow(a);
            } catch (Exception ex) {
                error(ex);
            }
        };
        java.util.function.Supplier<Long> selectedId = () -> {
            int row = table.getSelectedRow();
            return row < 0 ? null : Long.parseLong(model.getValueAt(row, 0).toString());
        };
        view.addActionListener(e -> {
            Long id = selectedId.get();
            if (id == null) {
                msg("Select a career first.");
                return;
            }
            try {
                details.setText(formatCareer(careerDAO.details(id)));
            } catch (Exception ex) {
                error(ex);
            }
        });
        save.addActionListener(e -> {
            Long id = selectedId.get();
            if (id == null) {
                msg("Select a career first.");
                return;
            }
            try {
                careerDAO.save(user.getId(), id);
                msg("Career saved to your shortlist.");
            } catch (Exception ex) {
                error(ex);
            }
        });
        remove.addActionListener(e -> {
            Long id = selectedId.get();
            if (id == null) {
                msg("Select a career first.");
                return;
            }
            try {
                careerDAO.remove(user.getId(), id);
                msg("Career removed from shortlist.");
            } catch (Exception ex) {
                error(ex);
            }
        });
        showSaved.addActionListener(e -> {
            try {
                model.setRowCount(0);
                for (String[] a : careerDAO.shortlist(user.getId())) model.addRow(a);
                details.setText("Showing your saved careers. Click Refresh Careers to return to the full active catalogue.");
            } catch (Exception ex) {
                error(ex);
            }
        });
        compare.addActionListener(e -> {
            int[] rows = table.getSelectedRows();
            if (rows.length != 2) {
                msg("Select exactly two careers to compare.");
                return;
            }
            try {
                String[] a = careerDAO.details(Long.parseLong(model.getValueAt(rows[0], 0).toString()));
                String[] b = careerDAO.details(Long.parseLong(model.getValueAt(rows[1], 0).toString()));
                String[] labels = {"Career", "Description", "Responsibilities", "Education", "Salary range", "Job outlook", "Growth opportunities", "Required skills"};
                StringBuilder out = new StringBuilder("CAREER COMPARISON\n\n");
                for (int i = 1; i < 9; i++) {
                    out.append(labels[i - 1]).append("\n").append(a[i]).append("\n\nVS.\n\n").append(b[i]).append("\n\n------------------------------\n\n");
                }
                JTextArea area = new JTextArea(out.toString(), 24, 70);
                area.setEditable(false);
                area.setLineWrap(true);
                area.setWrapStyleWord(true);
                JOptionPane.showMessageDialog(this, new JScrollPane(area), "Compare Careers", JOptionPane.INFORMATION_MESSAGE);
            } catch (Exception ex) {
                error(ex);
            }
        });
        refresh.addActionListener(e -> load.run());
        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.LEFT));
        for (JButton b : new JButton[]{refresh, view, save, remove, showSaved, compare}) buttons.add(b);
        JSplitPane split = new JSplitPane(JSplitPane.VERTICAL_SPLIT, new JScrollPane(table), new JScrollPane(details));
        split.setResizeWeight(.58);
        p.add(buttons, BorderLayout.NORTH);
        p.add(split, BorderLayout.CENTER);
        load.run();
        return p;
    }

    private String formatCareer(String[] a) {
        String[] labels = {"Career", "Name", "Description", "Responsibilities", "Education requirements", "Salary", "Job outlook", "Growth opportunities", "Required skills"};
        StringBuilder b = new StringBuilder();
        for (int i = 1; i < a.length; i++)
            b.append(labels[i]).append("\n").append(a[i] == null || a[i].isBlank() ? "Not specified" : a[i]).append("\n\n");
        return b.toString();
    }

    private JPanel roadmapPanel() {
        JPanel p = new JPanel(new BorderLayout(8, 8));
        JComboBox<String> careerBox = new JComboBox<>();
        Map<String, String[]> careerData = new LinkedHashMap<>();
        javax.swing.table.DefaultTableModel model = new javax.swing.table.DefaultTableModel(new String[]{"Phase", "Phase title", "Task", "Description", "Hours", "Status", "Resource"}, 0) {
            public boolean isCellEditable(int r, int c) {
                return false;
            }
        };
        JTable table = new JTable(model);
        JLabel progress = new JLabel("Generate recommendations first.");
        JButton load = new JButton("Load Careers"), generate = new JButton("Generate / Refresh Roadmap"), refresh = new JButton("Refresh Tasks"), toggle = new JButton("Mark Selected Complete / Incomplete");
        load.addActionListener(e -> {
            try {
                careerBox.removeAllItems();
                careerData.clear();
                for (String[] a : roadmapDAO.recommendedCareers(user.getId())) {
                    String label = a[1] + " (Result #" + a[2] + ")";
                    careerData.put(label, a);
                    careerBox.addItem(label);
                }
                if (careerBox.getItemCount() == 0) msg("Generate recommendations first.");
            } catch (Exception ex) {
                error(ex);
            }
        });
        Runnable reload = () -> {
            try {
                String label = (String) careerBox.getSelectedItem();
                if (label == null) return;
                String[] a = careerData.get(label);
                if (a == null) return;
                model.setRowCount(0);
                for (String[] t : roadmapDAO.tasks(user.getId(), Long.parseLong(a[0])))
                    model.addRow(new String[]{t[2], t[3], t[4], t[5], t[6], t[7], t[8]});
                progress.setText(roadmapDAO.progressSummary(user.getId(), Long.parseLong(a[0])));
            } catch (Exception ex) {
                error(ex);
            }
        };
        generate.addActionListener(e -> {
            try {
                String label = (String) careerBox.getSelectedItem();
                if (label == null) {
                    msg("Load and select a recommended career first.");
                    return;
                }
                String[] a = careerData.get(label);
                roadmapDAO.generate(user.getId(), Long.parseLong(a[0]), Long.parseLong(a[2]));
                reload.run();
                msg("Roadmap generated from the active Admin template.");
            } catch (Exception ex) {
                error(ex);
            }
        });
        refresh.addActionListener(e -> reload.run());
        toggle.addActionListener(e -> {
            int row = table.getSelectedRow();
            String label = (String) careerBox.getSelectedItem();
            if (row < 0 || label == null) {
                msg("Select a task first.");
                return;
            }
            try {
                String[] a = careerData.get(label);
                long roadmapId; // obtain roadmap id from task query
                List<String[]> tasks = roadmapDAO.tasks(user.getId(), Long.parseLong(a[0]));
                String[] t = tasks.get(row);
                roadmapId = Long.parseLong(t[0]);
                long taskId = Long.parseLong(t[1]);
                boolean done = !"COMPLETED".equals(t[7]);
                roadmapDAO.setCompleted(user.getId(), roadmapId, taskId, done);
                reload.run();
            } catch (Exception ex) {
                error(ex);
            }
        });
        JPanel top = new JPanel(new FlowLayout(FlowLayout.LEFT));
        top.add(load);
        top.add(careerBox);
        top.add(generate);
        top.add(refresh);
        top.add(toggle);
        p.add(top, BorderLayout.NORTH);
        p.add(new JScrollPane(table), BorderLayout.CENTER);
        p.add(progress, BorderLayout.SOUTH);
        load.doClick();
        return p;
    }

    private JPanel adminQuestionBank() {
        QuestionAdminDAO dao = new QuestionAdminDAO();
        JPanel p = new JPanel(new BorderLayout(8, 8));
        javax.swing.table.DefaultTableModel model = new javax.swing.table.DefaultTableModel(new String[]{"ID", "Type", "Difficulty", "Question", "Status"}, 0) {
            public boolean isCellEditable(int r, int c) {
                return false;
            }
        };
        JTable table = new JTable(model);
        Runnable load = () -> {
            try {
                model.setRowCount(0);
                for (String[] r : dao.list()) model.addRow(r);
            } catch (Exception ex) {
                error(ex);
            }
        };
        JButton refresh = new JButton("Refresh"), add = new JButton("Add Question"), edit = new JButton("Edit Selected"), toggle = new JButton("Activate / Deactivate"), remove = new JButton("Delete Selected");
        java.util.function.Consumer<Boolean> editor = editing -> {
            int row = table.getSelectedRow();
            if (editing && row < 0) {
                msg("Select a question first.");
                return;
            }
            Long id = editing ? Long.parseLong(model.getValueAt(row, 0).toString()) : null;
            String oldType = editing ? model.getValueAt(row, 1).toString() : "MCQ", oldDiff = editing ? model.getValueAt(row, 2).toString() : "MEDIUM", oldText = editing ? model.getValueAt(row, 3).toString() : "", oldExplanation = "";
            Integer oldMin = 1, oldMax = 5;
            if (editing) try {
                String[] detail = dao.details(id);
                oldText = detail[0];
                oldExplanation = detail[1];
                if (detail[2] != null) oldMin = Integer.valueOf(detail[2]);
                if (detail[3] != null) oldMax = Integer.valueOf(detail[3]);
            } catch (Exception ex) {
                error(ex);
                return;
            }
            JComboBox<String> type = new JComboBox<>(new String[]{"MCQ", "RATING"}), difficulty = new JComboBox<>(new String[]{"EASY", "MEDIUM", "HARD"});
            type.setSelectedItem(oldType);
            difficulty.setSelectedItem(oldDiff);
            JTextArea question = new JTextArea(oldText, 4, 32), explanation = new JTextArea(oldExplanation, 2, 32);
            JTextField[] opts = {new JTextField(), new JTextField(), new JTextField(), new JTextField()};
            JComboBox<String> correct = new JComboBox<>(new String[]{"Option 1", "Option 2", "Option 3", "Option 4"});
            JComboBox<Integer> min = new JComboBox<>(new Integer[]{1, 0, 2}), max = new JComboBox<>(new Integer[]{5, 4, 6, 10});
            min.setSelectedItem(oldMin);
            max.setSelectedItem(oldMax);
            JList<String> categoryList = new JList<>();
            categoryList.setSelectionMode(ListSelectionModel.MULTIPLE_INTERVAL_SELECTION);
            List<String[]> categoryRows = new ArrayList<>();
            try {
                categoryRows = dao.categories();
                categoryList.setListData(categoryRows.stream().map(a -> a[1]).toArray(String[]::new));
                if (id != null) {
                    Set<Long> selected = new HashSet<>(dao.mappedCategories(id));
                    for (int z = 0; z < categoryRows.size(); z++)
                        if (selected.contains(Long.parseLong(categoryRows.get(z)[0])))
                            categoryList.addSelectionInterval(z, z);
                }
            } catch (Exception ex) {
                error(ex);
            }
            if (editing && "MCQ".equals(oldType)) try {
                List<String[]> old = dao.options(id);
                for (int i = 0; i < Math.min(4, old.size()); i++) {
                    opts[i].setText(old.get(i)[0]);
                    if (Boolean.parseBoolean(old.get(i)[1])) correct.setSelectedIndex(i);
                }
            } catch (Exception ex) {
                error(ex);
            }
            JPanel f = new JPanel(new GridLayout(0, 2, 6, 6));
            f.add(new JLabel("Type"));
            f.add(type);
            f.add(new JLabel("Difficulty"));
            f.add(difficulty);
            f.add(new JLabel("Question"));
            f.add(new JScrollPane(question));
            f.add(new JLabel("Explanation (optional)"));
            f.add(new JScrollPane(explanation));
            for (int i = 0; i < 4; i++) {
                f.add(new JLabel("Option " + (i + 1)));
                f.add(opts[i]);
            }
            f.add(new JLabel("Correct option (MCQ)"));
            f.add(correct);
            f.add(new JLabel("Rating minimum"));
            f.add(min);
            f.add(new JLabel("Rating maximum"));
            f.add(max);
            f.add(new JLabel("Categories (multi-select)"));
            f.add(new JScrollPane(categoryList));
            type.addActionListener(ev -> {
                boolean mcq = "MCQ".equals(type.getSelectedItem());
                for (JTextField o : opts) o.setEnabled(mcq);
                correct.setEnabled(mcq);
                min.setEnabled(!mcq);
                max.setEnabled(!mcq);
            });
            type.setSelectedItem(type.getSelectedItem());
            if (JOptionPane.showConfirmDialog(this, new JScrollPane(f), editing ? "Edit Question" : "Add Question", JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE) == JOptionPane.OK_OPTION)
                try {
                    List<String> options = new ArrayList<>();
                    boolean blankSeen = false;
                    for (JTextField o : opts) {
                        if (o.getText().isBlank()) blankSeen = true;
                        else {
                            if (blankSeen)
                                throw new IllegalArgumentException("Fill MCQ options in order without leaving gaps.");
                            options.add(o.getText());
                        }
                    }
                    String t = type.getSelectedItem().toString();
                    long savedId = dao.save(id, t, difficulty.getSelectedItem().toString(), question.getText(), explanation.getText(), "RATING".equals(t) ? (Integer) min.getSelectedItem() : null, "RATING".equals(t) ? (Integer) max.getSelectedItem() : null, options, "MCQ".equals(t) ? correct.getSelectedIndex() : -1);
                    List<Long> cats = new ArrayList<>();
                    for (int ix : categoryList.getSelectedIndices()) cats.add(Long.parseLong(categoryRows.get(ix)[0]));
                    dao.setCategories(savedId, cats);
                    load.run();
                } catch (Exception ex) {
                    error(ex);
                }
        };
        refresh.addActionListener(e -> load.run());
        add.addActionListener(e -> editor.accept(false));
        edit.addActionListener(e -> editor.accept(true));
        toggle.addActionListener(e -> {
            int row = table.getSelectedRow();
            if (row < 0) {
                msg("Select a question first.");
                return;
            }
            try {
                dao.setActive(Long.parseLong(model.getValueAt(row, 0).toString()), !"ACTIVE".equals(model.getValueAt(row, 4)));
                load.run();
            } catch (Exception ex) {
                error(ex);
            }
        });
        remove.addActionListener(e -> {
            int row = table.getSelectedRow();
            if (row < 0) {
                msg("Select a question first.");
                return;
            }
            if (JOptionPane.showConfirmDialog(this, "Delete this question? Historical answer snapshots will remain, but the question link will be cleared.", "Confirm deletion", JOptionPane.YES_NO_OPTION) != JOptionPane.YES_OPTION)
                return;
            try {
                dao.delete(Long.parseLong(model.getValueAt(row, 0).toString()));
                load.run();
            } catch (Exception ex) {
                error(ex);
            }
        });
        JPanel top = new JPanel(new FlowLayout(FlowLayout.LEFT));
        top.add(refresh);
        top.add(add);
        top.add(edit);
        top.add(toggle);
        top.add(remove);
        p.add(top, BorderLayout.NORTH);
        p.add(new JScrollPane(table));
        load.run();
        return p;
    }

    private JPanel databaseBackupPanel() {
        JPanel p = new JPanel(new BorderLayout(12, 12));
        p.setBorder(new EmptyBorder(20, 20, 20, 20));
        JTextArea note = new JTextArea("Manual MySQL backup and restore. Requires mysqldump and mysql command-line tools installed and available on PATH. Restore overwrites matching database objects/data and can cause permanent data loss. Always create a backup first.");
        note.setEditable(false);
        note.setLineWrap(true);
        note.setWrapStyleWord(true);
        JButton backup = new JButton("Create SQL Backup"), restore = new JButton("Restore from SQL Backup");
        backup.addActionListener(e -> {
            JFileChooser fc = new JFileChooser();
            fc.setSelectedFile(new java.io.File("pathfinder-backup-" + java.time.LocalDate.now() + ".sql"));
            if (fc.showSaveDialog(this) != JFileChooser.APPROVE_OPTION) return;
            try {
                com.pathfinder.utils.DatabaseBackupService.backup(fc.getSelectedFile().toPath());
                msg("Backup created: " + fc.getSelectedFile());
            } catch (Exception ex) {
                error(ex);
            }
        });
        restore.addActionListener(e -> {
            JFileChooser fc = new JFileChooser();
            fc.setFileFilter(new javax.swing.filechooser.FileNameExtensionFilter("MySQL SQL backup (*.sql)", "sql"));
            if (fc.showOpenDialog(this) != JFileChooser.APPROVE_OPTION) return;
            int confirm = JOptionPane.showConfirmDialog(this, "This will execute the selected SQL file against the configured PathFinder database. Existing tables/data may be replaced or deleted. Continue only if you understand the dump contents and have a fresh backup.", "Destructive database restore", JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE);
            if (confirm != JOptionPane.YES_OPTION) return;
            try {
                com.pathfinder.utils.DatabaseBackupService.restore(fc.getSelectedFile().toPath());
                msg("SQL restore process completed. Restart PathFinder and verify the data.");
            } catch (Exception ex) {
                error(ex);
            }
        });
        JPanel actions = new JPanel(new FlowLayout(FlowLayout.LEFT));
        actions.add(backup);
        actions.add(restore);
        p.add(note, BorderLayout.NORTH);
        p.add(actions, BorderLayout.CENTER);
        return p;
    }

    private JPanel notificationControlsPanel() {
        JPanel p = new JPanel(new BorderLayout(8, 8));
        NotificationDAO dao = new NotificationDAO();
        javax.swing.table.DefaultTableModel m = new javax.swing.table.DefaultTableModel(new String[]{"Notification Type", "Status", "Last Updated"}, 0) {
            public boolean isCellEditable(int r, int c) {
                return false;
            }
        };
        JTable t = new JTable(m);
        JButton refresh = new JButton("Refresh"), toggle = new JButton("Enable / Disable Selected Type");
        Runnable load = () -> {
            try {
                m.setRowCount(0);
                for (String[] row : dao.settings()) m.addRow(row);
            } catch (Exception ex) {
                error(ex);
            }
        };
        refresh.addActionListener(e -> load.run());
        toggle.addActionListener(e -> {
            int r = t.getSelectedRow();
            if (r < 0) {
                msg("Select a notification type first.");
                return;
            }
            String type = m.getValueAt(r, 0).toString();
            boolean enable = "Disabled".equals(m.getValueAt(r, 1));
            try {
                dao.setTypeEnabled(type, enable);
                load.run();
            } catch (Exception ex) {
                error(ex);
            }
        });
        JPanel bar = new JPanel(new FlowLayout(FlowLayout.LEFT));
        bar.add(refresh);
        bar.add(toggle);
        p.add(bar, BorderLayout.NORTH);
        p.add(new JScrollPane(t));
        load.run();
        return p;
    }

    private JPanel notificationsPanel() {
        NotificationDAO dao = new NotificationDAO();
        JPanel p = new JPanel(new BorderLayout(8, 8));
        javax.swing.table.DefaultTableModel m = new javax.swing.table.DefaultTableModel(new String[]{"ID", "Title", "Message", "Created", "Status"}, 0) {
            public boolean isCellEditable(int r, int c) {
                return false;
            }
        };
        JTable t = new JTable(m);
        JButton refresh = new JButton("Refresh"), read = new JButton("Mark Selected Read");
        Runnable load = () -> {
            try {
                m.setRowCount(0);
                for (String[] r : dao.list(user.getId())) m.addRow(r);
            } catch (Exception ex) {
                error(ex);
            }
        };
        refresh.addActionListener(e -> load.run());
        read.addActionListener(e -> {
            int row = t.getSelectedRow();
            if (row < 0) {
                msg("Select a notification.");
                return;
            }
            try {
                dao.markRead(user.getId(), Long.parseLong(m.getValueAt(row, 0).toString()));
                load.run();
            } catch (Exception ex) {
                error(ex);
            }
        });
        JPanel top = new JPanel(new FlowLayout(FlowLayout.LEFT));
        top.add(refresh);
        top.add(read);
        p.add(top, BorderLayout.NORTH);
        p.add(new JScrollPane(t));
        load.run();
        return p;
    }

    private JPanel adminRoadmaps() {
        JPanel p = new JPanel(new BorderLayout(8, 8));
        JComboBox<String> careers = new JComboBox<>();
        Map<String, String> ids = new LinkedHashMap<>();
        JTextField template = new JTextField(18);
        JTextField[] phases = {new JTextField("Beginner Fundamentals"), new JTextField("Intermediate Practice"), new JTextField("Advanced Projects")};
        JTextField[] tasks = {new JTextField(), new JTextField(), new JTextField()};
        JButton create = new JButton("Create 3-Phase Roadmap Template"), manage = new JButton("Manage Template Tasks");
        JTextArea note = new JTextArea("Create a starter template, then use Manage Template Tasks to add multiple tasks to each phase and attach optional skills/resources.");
        note.setEditable(false);
        note.setLineWrap(true);
        note.setWrapStyleWord(true);
        try {
            for (String[] c : roadmapDAO.activeCareers()) {
                String label = c[1] + " (#" + c[0] + ")";
                ids.put(label, c[0]);
                careers.addItem(label);
            }
        } catch (Exception ex) {
            error(ex);
        }
        JPanel form = new JPanel(new GridLayout(0, 2, 8, 8));
        form.setBorder(new EmptyBorder(18, 18, 18, 18));
        form.add(new JLabel("Career"));
        form.add(careers);
        form.add(new JLabel("Template name"));
        form.add(template);
        String[] levels = {"Beginner phase title", "Intermediate phase title", "Advanced phase title"};
        for (int i = 0; i < 3; i++) {
            form.add(new JLabel(levels[i]));
            form.add(phases[i]);
            form.add(new JLabel(levels[i] + " task"));
            form.add(tasks[i]);
        }
        form.add(create);
        form.add(manage);
        create.addActionListener(e -> {
            String career = (String) careers.getSelectedItem();
            if (career == null) {
                msg("Add active careers first.");
                return;
            }
            String[] pt = new String[3], tt = new String[3];
            for (int i = 0; i < 3; i++) {
                pt[i] = phases[i].getText().trim();
                tt[i] = tasks[i].getText().trim();
                if (pt[i].isEmpty() || tt[i].isEmpty()) {
                    msg("All phase titles and task titles are required.");
                    return;
                }
            }
            try {
                roadmapDAO.createStarterTemplate(Long.parseLong(ids.get(career)), template.getText().trim(), pt, tt);
                msg("Roadmap template created.");
            } catch (Exception ex) {
                error(ex);
            }
        });
        manage.addActionListener(e -> {
            String career = (String) careers.getSelectedItem();
            if (career == null) return;
            manageRoadmapTasks(Long.parseLong(ids.get(career)));
        });
        p.add(form, BorderLayout.NORTH);
        p.add(new JScrollPane(note), BorderLayout.CENTER);
        return p;
    }

    private void manageRoadmapTasks(long careerId) {
        try {
            List<String[]> templates = roadmapDAO.templatesForCareer(careerId);
            if (templates.isEmpty()) {
                msg("Create an active template first.");
                return;
            }
            JComboBox<String> templateBox = new JComboBox<>();
            Map<String, Long> templateIds = new LinkedHashMap<>();
            for (String[] x : templates) {
                String label = x[1] + " (#" + x[0] + ")";
                templateIds.put(label, Long.parseLong(x[0]));
                templateBox.addItem(label);
            }
            JComboBox<String> phaseBox = new JComboBox<>();
            Map<String, Long> phaseIds = new LinkedHashMap<>();
            JComboBox<String> skillBox = new JComboBox<>();
            Map<String, Long> skillIds = new LinkedHashMap<>();
            skillBox.addItem("-- No skill mapping --");
            skillIds.put("-- No skill mapping --", null);
            for (String[] x : resourceDAO.listSkills()) {
                String label = x[1] + " (#" + x[0] + ")";
                skillBox.addItem(label);
                skillIds.put(label, Long.parseLong(x[0]));
            }
            JComboBox<String> resourceBox = new JComboBox<>();
            Map<String, Long> resourceIds = new LinkedHashMap<>();
            resourceBox.addItem("-- No resource --");
            resourceIds.put("-- No resource --", null);
            for (String[] x : resourceDAO.listAdmin())
                if ("ACTIVE".equals(x[7])) {
                    String label = x[1] + " (#" + x[0] + ")";
                    resourceBox.addItem(label);
                    resourceIds.put(label, Long.parseLong(x[0]));
                }
            JTextField title = new JTextField(), hours = new JTextField();
            JTextArea desc = new JTextArea(3, 24);
            DefaultTableModel tm = new DefaultTableModel(new String[]{"Task ID", "Title", "Description", "Hours", "Status"}, 0) {
                public boolean isCellEditable(int r, int c) {
                    return false;
                }
            };
            JTable table = new JTable(tm);
            JButton add = new JButton("Add Task"), deactivate = new JButton("Deactivate Task"), activate = new JButton("Activate Task"), refresh = new JButton("Refresh");
            Runnable loadPhases = () -> {
                try {
                    phaseBox.removeAllItems();
                    phaseIds.clear();
                    for (String[] x : roadmapDAO.phasesForTemplate(templateIds.get(templateBox.getSelectedItem()))) {
                        String label = x[1] + " — " + x[2];
                        phaseIds.put(label, Long.parseLong(x[0]));
                        phaseBox.addItem(label);
                    }
                    loadTasks(phaseBox, phaseIds, tm);
                } catch (Exception ex) {
                    error(ex);
                }
            };
            templateBox.addActionListener(e -> loadPhases.run());
            phaseBox.addActionListener(e -> {
                try {
                    loadTasks(phaseBox, phaseIds, tm);
                } catch (Exception ex) {
                    error(ex);
                }
            });
            refresh.addActionListener(e -> {
                try {
                    loadTasks(phaseBox, phaseIds, tm);
                } catch (Exception ex) {
                    error(ex);
                }
            });
            add.addActionListener(e -> {
                try {
                    String h = hours.getText().trim();
                    Double hv = h.isEmpty() ? null : Double.valueOf(h);
                    if (hv != null && hv < 0) throw new IllegalArgumentException("Hours cannot be negative.");
                    roadmapDAO.addTask(phaseIds.get(phaseBox.getSelectedItem()), title.getText(), desc.getText(), hv, skillIds.get(skillBox.getSelectedItem()), resourceIds.get(resourceBox.getSelectedItem()));
                    title.setText("");
                    desc.setText("");
                    hours.setText("");
                    loadTasks(phaseBox, phaseIds, tm);
                } catch (Exception ex) {
                    error(ex);
                }
            });
            java.util.function.Consumer<Boolean> taskState = active -> {
                int row = table.getSelectedRow();
                if (row < 0) {
                    msg("Select a task.");
                    return;
                }
                try {
                    roadmapDAO.setTaskActive(Long.parseLong(tm.getValueAt(row, 0).toString()), active);
                    loadTasks(phaseBox, phaseIds, tm);
                } catch (Exception ex) {
                    error(ex);
                }
            };
            deactivate.addActionListener(e -> taskState.accept(false));
            activate.addActionListener(e -> taskState.accept(true));
            JPanel fields = new JPanel(new GridLayout(0, 2, 6, 6));
            fields.add(new JLabel("Template"));
            fields.add(templateBox);
            fields.add(new JLabel("Phase"));
            fields.add(phaseBox);
            fields.add(new JLabel("Task title"));
            fields.add(title);
            fields.add(new JLabel("Description"));
            fields.add(new JScrollPane(desc));
            fields.add(new JLabel("Estimated hours"));
            fields.add(hours);
            fields.add(new JLabel("Related skill"));
            fields.add(skillBox);
            fields.add(new JLabel("Learning resource"));
            fields.add(resourceBox);
            fields.add(add);
            fields.add(refresh);
            JPanel bottom = new JPanel(new FlowLayout(FlowLayout.LEFT));
            bottom.add(deactivate);
            bottom.add(activate);
            JPanel panel = new JPanel(new BorderLayout(6, 6));
            panel.add(fields, BorderLayout.NORTH);
            panel.add(new JScrollPane(table), BorderLayout.CENTER);
            panel.add(bottom, BorderLayout.SOUTH);
            loadPhases.run();
            JOptionPane.showMessageDialog(this, panel, "Manage Roadmap Tasks", JOptionPane.PLAIN_MESSAGE);
        } catch (Exception ex) {
            error(ex);
        }
    }

    private void loadTasks(JComboBox<String> phaseBox, Map<String, Long> phaseIds, DefaultTableModel model) throws SQLException {
        model.setRowCount(0);
        Long id = phaseIds.get(phaseBox.getSelectedItem());
        if (id == null) return;
        for (String[] r : roadmapDAO.tasksForPhase(id)) model.addRow(r);
    }

    private JPanel studentResources() {
        JPanel p = new JPanel(new BorderLayout(8, 8));
        String[] cols = {"ID", "Title", "Type", "Difficulty", "Access", "URL", "Description"};
        javax.swing.table.DefaultTableModel model = new javax.swing.table.DefaultTableModel(cols, 0) {
            public boolean isCellEditable(int r, int c) {
                return false;
            }
        };
        JTable table = new JTable(model);
        JTextField search = new JTextField(16);
        JComboBox<String> diff = new JComboBox<>(new String[]{"ALL", "BEGINNER", "INTERMEDIATE", "ADVANCED"}), access = new JComboBox<>(new String[]{"ALL", "FREE", "PAID"});
        JButton refresh = new JButton("Search / Refresh"), open = new JButton("Open Selected Link");
        refresh.addActionListener(e -> {
            try {
                model.setRowCount(0);
                for (String[] r : resourceDAO.list(search.getText().trim(), diff.getSelectedItem().toString(), access.getSelectedItem().toString()))
                    model.addRow(r);
            } catch (Exception ex) {
                error(ex);
            }
        });
        open.addActionListener(e -> {
            int row = table.getSelectedRow();
            if (row < 0) {
                msg("Select a resource.");
                return;
            }
            try {
                Desktop.getDesktop().browse(java.net.URI.create(model.getValueAt(row, 5).toString()));
            } catch (Exception ex) {
                error(ex);
            }
        });
        JPanel top = new JPanel(new FlowLayout(FlowLayout.LEFT));
        top.add(new JLabel("Search"));
        top.add(search);
        top.add(diff);
        top.add(access);
        top.add(refresh);
        top.add(open);
        p.add(top, BorderLayout.NORTH);
        p.add(new JScrollPane(table));
        refresh.doClick();
        return p;
    }

    private JPanel adminResources() {
        JPanel p = new JPanel(new BorderLayout(8, 8));
        String[] cols = {"ID", "Title", "Type", "Difficulty", "Access", "URL", "Description"};
        javax.swing.table.DefaultTableModel model = new javax.swing.table.DefaultTableModel(cols, 0) {
            public boolean isCellEditable(int r, int c) {
                return false;
            }
        };
        JTable table = new JTable(model);
        JButton refresh = new JButton("Refresh"), add = new JButton("Add Resource"), deactivate = new JButton("Deactivate Selected"), activate = new JButton("Activate Selected"), mapSkills = new JButton("Manage Skill Mapping");
        Runnable load = () -> {
            try {
                model.setRowCount(0);
                for (String[] r : resourceDAO.listAdmin()) model.addRow(r);
            } catch (Exception ex) {
                error(ex);
            }
        };
        refresh.addActionListener(e -> load.run());
        add.addActionListener(e -> {
            JTextField title = new JTextField(), url = new JTextField(), desc = new JTextField();
            JComboBox<String> type = new JComboBox<>(new String[]{"YOUTUBE", "COURSE", "DOCUMENTATION", "PRACTICE", "OTHER"}), dif = new JComboBox<>(new String[]{"BEGINNER", "INTERMEDIATE", "ADVANCED"}), acc = new JComboBox<>(new String[]{"FREE", "PAID"});
            Object[] f = {"Title", title, "Description", desc, "URL", url, "Type", type, "Difficulty", dif, "Access", acc};
            if (JOptionPane.showConfirmDialog(this, f, "Add learning resource", JOptionPane.OK_CANCEL_OPTION) == JOptionPane.OK_OPTION)
                try {
                    resourceDAO.add(title.getText(), desc.getText(), url.getText(), type.getSelectedItem().toString(), dif.getSelectedItem().toString(), acc.getSelectedItem().toString());
                    load.run();
                } catch (Exception ex) {
                    error(ex);
                }
        });
        java.util.function.Consumer<Boolean> state = active -> {
            int row = table.getSelectedRow();
            if (row < 0) {
                msg("Select a resource.");
                return;
            }
            try {
                resourceDAO.setActive(Long.parseLong(model.getValueAt(row, 0).toString()), active);
                load.run();
            } catch (Exception ex) {
                error(ex);
            }
        };
        deactivate.addActionListener(e -> state.accept(false));
        activate.addActionListener(e -> state.accept(true));
        mapSkills.addActionListener(e -> {
            int row = table.getSelectedRow();
            if (row < 0) {
                msg("Select a resource first.");
                return;
            }
            manageResourceSkills(Long.parseLong(model.getValueAt(row, 0).toString()));
        });
        JPanel top = new JPanel(new FlowLayout(FlowLayout.LEFT));
        top.add(refresh);
        top.add(add);
        top.add(deactivate);
        top.add(activate);
        top.add(mapSkills);
        p.add(top, BorderLayout.NORTH);
        p.add(new JScrollPane(table));
        load.run();
        return p;
    }

    private void manageResourceSkills(long resourceId) {
        try {
            List<String[]> skills = resourceDAO.listSkills();
            if (skills.isEmpty()) {
                msg("Create active skills in Catalogues first.");
                return;
            }
            Set<Long> selected = resourceDAO.mappedSkillIds(resourceId);
            JPanel panel = new JPanel(new GridLayout(0, 1));
            List<JCheckBox> boxes = new ArrayList<>();
            Map<JCheckBox, Long> ids = new LinkedHashMap<>();
            for (String[] x : skills) {
                JCheckBox box = new JCheckBox(x[1], selected.contains(Long.parseLong(x[0])));
                boxes.add(box);
                ids.put(box, Long.parseLong(x[0]));
                panel.add(box);
            }
            if (JOptionPane.showConfirmDialog(this, new JScrollPane(panel), "Map Resource to Skills", JOptionPane.OK_CANCEL_OPTION) == JOptionPane.OK_OPTION) {
                Set<Long> values = new LinkedHashSet<>();
                for (JCheckBox b : boxes) if (b.isSelected()) values.add(ids.get(b));
                resourceDAO.replaceSkillMappings(resourceId, values);
                msg("Resource skill mappings saved.");
            }
        } catch (Exception ex) {
            error(ex);
        }
    }

    private JPanel wrap(String title, JComponent c) {
        JPanel p = new JPanel(new BorderLayout());
        p.add(new JLabel(title), BorderLayout.NORTH);
        p.add(new JScrollPane(c));
        return p;
    }

    private void logout() {
        try {
            auth.logLogout(user.getId());
        } catch (Exception ignored) {
        }
        new LoginFrame(auth).setVisible(true);
        dispose();
    }

    private void msg(String s) {
        JOptionPane.showMessageDialog(this, s);
    }

    private void error(Exception e) {
        JOptionPane.showMessageDialog(this, e.getMessage(), "Error", JOptionPane.ERROR_MESSAGE);
    }
}
