package com.schedguard;

import javax.swing.*;
import javax.swing.border.*;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.table.*;
import javax.swing.text.JTextComponent;
import java.awt.*;
import java.awt.event.*;
import java.awt.geom.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.time.temporal.TemporalAdjusters;
import java.util.*;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Student Scheduler - a personal weekly timetable manager.
 *
 * Layout follows the supplied mock-up: login/register tabs, icon sidebar,
 * dashboard with a real time-grid week calendar, My Classes table, Search,
 * Reports (with a bar chart), Settings and About.
 */
public class SchedGuardApp extends JFrame {

    // ------------------------------------------------------------------
    // Theme
    // ------------------------------------------------------------------
    private static final Color NAVY = new Color(6, 33, 83);
    private static final Color NAV_HOVER = new Color(20, 58, 120);
    private static final Color BLUE = new Color(21, 101, 224);
    private static final Color BLUE_DARK = new Color(14, 82, 190);
    private static final Color BG = new Color(243, 247, 252);
    private static final Color TEXT = new Color(24, 38, 61);
    private static final Color MUTED = new Color(100, 116, 139);
    private static final Color LINE = new Color(222, 230, 241);
    private static final Color FIELD_LINE = new Color(203, 213, 228);
    private static final Color DANGER = new Color(220, 53, 69);
    private static final Color OK_GREEN = new Color(22, 128, 74);

    /** Calendar block colours (fill / outline), one pair per subject. */
    private static final Color[] FILLS = {
            new Color(219, 234, 254), new Color(237, 233, 254), new Color(220, 252, 231),
            new Color(254, 243, 199), new Color(254, 226, 226), new Color(207, 250, 254)
    };
    private static final Color[] STROKES = {
            new Color(59, 130, 246), new Color(139, 92, 246), new Color(34, 160, 90),
            new Color(236, 160, 20), new Color(239, 90, 100), new Color(6, 170, 200)
    };

    private static final List<String> DAYS = List.of(
            "Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday", "Sunday");

    private static final Pattern EMAIL =
            Pattern.compile("^[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$");
    private static final Pattern SUBJECT_CODE =
            Pattern.compile("^[A-Za-z0-9][A-Za-z0-9 ._-]{0,19}$");

    private static final File DATA_DIR =
            new File(System.getProperty("user.home"), ".student-scheduler");
    private static final File USERS_FILE = new File(DATA_DIR, "users.txt");
    private static final java.util.prefs.Preferences PREFS =
            java.util.prefs.Preferences.userNodeForPackage(SchedGuardApp.class);

    /** Green login palette taken from the SchedGuard HTML prototype. */
    private static final Color G_FOREST_950 = new Color(0x05, 0x2e, 0x16);
    private static final Color G_FOREST_900 = new Color(0x14, 0x53, 0x2d);
    private static final Color G_FOREST_800 = new Color(0x11, 0x5e, 0x3b);
    private static final Color G_EMERALD_700 = new Color(0x15, 0x80, 0x3d);
    private static final Color G_EMERALD_600 = new Color(0x16, 0xa3, 0x4a);
    private static final Color G_EMERALD_500 = new Color(0x22, 0xc5, 0x5e);
    private static final Color G_MINT_400 = new Color(0x4a, 0xde, 0x80);
    private static final Color G_MINT_300 = new Color(0x86, 0xef, 0xac);
    private static final Color G_MINT_100 = new Color(0xdc, 0xfc, 0xe7);
    private static final Color G_MINT_50 = new Color(0xf4, 0xfa, 0xf6);
    private static final Color G_MUTED = new Color(0x4b, 0x68, 0x5a);
    private static final Color G_PILL_LINE = new Color(0xc5, 0xdf, 0xd0);
    private static final Color G_HINT = new Color(0x7d, 0x96, 0x89);
    private static final File CLASSES_FILE = new File(DATA_DIR, "classes.txt");

    // ------------------------------------------------------------------
    // State
    // ------------------------------------------------------------------
    private User currentUser;
    private final List<ClassItem> classes = new ArrayList<>();

    private CardLayout cardLayout;
    private JPanel mainCards;
    private String activePage = "Dashboard";
    private final Map<String, FlatButton> navButtons = new LinkedHashMap<>();

    // dashboard
    private LocalDate weekStart = mondayOf(LocalDate.now());
    private WeekCalendar weekCalendar;
    private JLabel weekRangeLabel;
    private JLabel totalValue, statusValue, statusNote, nextValue, nextNote, emptyHint;

    // my classes
    private DefaultTableModel tableModel;
    private JTable classTable;
    private final List<ClassItem> tableRows = new ArrayList<>();
    private JLabel classCountLabel;

    // search
    private JTable searchTable;
    private final List<ClassItem> searchRows = new ArrayList<>();
    private JTextField searchField;
    private JComboBox<String> searchBy;
    private JLabel searchCountLabel;

    // pages that are rebuilt when data changes
    private JPanel reportsPage;
    private JPanel settingsPage;

    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> {
            try {
                UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName());
            } catch (Exception ignored) {
            }
            new SchedGuardApp().showProfiles();
        });
    }

    public SchedGuardApp() {
        setTitle("Student Scheduler");
        setMinimumSize(new Dimension(1100, 700));
        setSize(1380, 840);
        setLocationRelativeTo(null);
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        DATA_DIR.mkdirs();
    }

    // ==================================================================
    // LOGIN / REGISTER
    // ==================================================================

    private void showLogin() {
        showLogin(null);
    }

    /** Login window; {@code preset} (may be null) is the saved profile the person clicked. */
    private void showLogin(User preset) {
        currentUser = null;
        classes.clear();

        GreenBackdrop root = new GreenBackdrop();
        root.setLayout(new GridBagLayout());
        root.add(buildLoginWindow(preset));

        setContentPane(root);
        revalidate();
        repaint();
        setVisible(true);
    }

    /** Centered "desktop window" card that follows the SchedGuard HTML prototype. */
    private JPanel buildLoginWindow(User preset) {
        WindowCard card = new WindowCard();
        card.setLayout(new BoxLayout(card, BoxLayout.Y_AXIS));
        card.setBorder(new EmptyBorder(WindowCard.SHADOW + 26, WindowCard.SHADOW + 30,
                WindowCard.SHADOW + 30, WindowCard.SHADOW + 30));
        boolean hasProfiles = !visibleProfiles().isEmpty();
        card.setPreferredSize(new Dimension(430 + WindowCard.SHADOW * 2,
                (hasProfiles ? 660 : 620) + WindowCard.SHADOW * 2));

        Emblem emblem = new Emblem();
        emblem.setAlignmentX(Component.CENTER_ALIGNMENT);
        JLabel title = new JLabel("SchedGuard");
        title.setFont(f(Font.BOLD, 28));
        title.setForeground(G_FOREST_900);
        title.setAlignmentX(Component.CENTER_ALIGNMENT);
        JLabel tagline = new JLabel("Plan  \u2022  Organize  \u2022  Succeed");
        tagline.setFont(f(Font.BOLD, 13));
        tagline.setForeground(G_FOREST_800);
        tagline.setAlignmentX(Component.CENTER_ALIGNMENT);

        CardLayout authLayout = new CardLayout();
        JPanel forms = new JPanel(authLayout);
        forms.setOpaque(false);
        forms.setAlignmentX(Component.CENTER_ALIGNMENT);

        AuthForm login = makeAuthForm(false, preset);
        AuthForm register = makeAuthForm(true, null);
        forms.add(login.panel, "login");
        forms.add(register.panel, "register");

        login.switchLink.addActionListener(e -> {
            authLayout.show(forms, "register");
            getRootPane().setDefaultButton(register.submit);
        });
        register.switchLink.addActionListener(e -> {
            authLayout.show(forms, "login");
            getRootPane().setDefaultButton(login.submit);
        });

        card.add(emblem);
        card.add(Box.createVerticalStrut(4));
        card.add(title);
        card.add(Box.createVerticalStrut(4));
        card.add(tagline);
        if (preset != null) {
            card.add(Box.createVerticalStrut(10));
            UserBadge badge = new UserBadge(preset.name, preset.email, avatarColor(preset.email));
            badge.setAlignmentX(Component.CENTER_ALIGNMENT);
            card.add(badge);
            card.add(Box.createVerticalStrut(14));
        } else {
            card.add(Box.createVerticalStrut(22));
        }
        card.add(forms);

        SwingUtilities.invokeLater(() -> {
            getRootPane().setDefaultButton(login.submit);
            if (login.focus != null) {
                login.focus.requestFocusInWindow();
            }
        });
        return card;
    }

    private AuthForm makeAuthForm(boolean register, User preset) {
        AuthForm form = new AuthForm();

        JPanel panel = new JPanel();
        panel.setOpaque(false);
        panel.setLayout(new BoxLayout(panel, BoxLayout.Y_AXIS));

        HintField name = new HintField("Full name");
        HintField email = new HintField(register ? "Email address" : "Email");
        HintPassword pw = new HintPassword("Password");
        HintPassword confirm = new HintPassword("Confirm password");

        JCheckBox remember = null;
        if (preset != null && !register) {
            email.setText(preset.email);
            email.setEditable(false);
        }

        if (register) {
            panel.add(new PillField("user", name, null));
            panel.add(Box.createVerticalStrut(12));
        }
        panel.add(new PillField("mail", email, null));
        panel.add(Box.createVerticalStrut(12));
        panel.add(new PillField("lock", pw, eyeToggle(pw)));
        panel.add(Box.createVerticalStrut(12));
        if (register) {
            panel.add(new PillField("lock", confirm, eyeToggle(confirm)));
            panel.add(Box.createVerticalStrut(12));
        }

        if (!register) {
            remember = new JCheckBox("Remember Me");
            remember.setSelected(true);
            remember.setOpaque(false);
            remember.setFocusPainted(false);
            remember.setFont(f(Font.BOLD, 12));
            remember.setForeground(G_FOREST_900);
            remember.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));

            JButton forgot = linkButton("Forgot Password?");
            forgot.setForeground(G_EMERALD_700);
            forgot.setFont(f(Font.BOLD, 12));
            forgot.addActionListener(e -> showForgotPassword(email.getText().trim()));

            JPanel row = new JPanel(new BorderLayout());
            row.setOpaque(false);
            row.setAlignmentX(Component.LEFT_ALIGNMENT);
            row.setBorder(new EmptyBorder(0, 4, 0, 6));
            row.setMaximumSize(new Dimension(Integer.MAX_VALUE, 30));
            row.add(remember, BorderLayout.WEST);
            row.add(forgot, BorderLayout.EAST);
            panel.add(row);
        }
        final JCheckBox rememberBox = remember;

        JLabel msg = new JLabel(" ");
        msg.setFont(f(Font.PLAIN, 12));
        msg.setForeground(DANGER);
        msg.setAlignmentX(Component.LEFT_ALIGNMENT);
        msg.setBorder(new EmptyBorder(0, 6, 0, 0));
        panel.add(Box.createVerticalStrut(4));
        panel.add(msg);
        panel.add(Box.createVerticalStrut(6));

        GradientPillButton submit = new GradientPillButton(register ? "Create Account" : "Login");
        submit.setFont(f(Font.BOLD, 14));
        submit.setPreferredSize(new Dimension(300, 46));
        submit.setMaximumSize(new Dimension(Integer.MAX_VALUE, 46));
        submit.setAlignmentX(Component.LEFT_ALIGNMENT);
        panel.add(submit);
        if (!register && !visibleProfiles().isEmpty()) {
            panel.add(Box.createVerticalStrut(10));
            OutlinePillButton back = new OutlinePillButton("\u2190  Back");
            back.setPreferredSize(new Dimension(190, 38));
            back.setMaximumSize(new Dimension(190, 38));
            back.setAlignmentX(Component.CENTER_ALIGNMENT);
            back.addActionListener(e -> showProfiles());
            JPanel backRow = new JPanel(new FlowLayout(FlowLayout.CENTER, 0, 0));
            backRow.setOpaque(false);
            backRow.setAlignmentX(Component.LEFT_ALIGNMENT);
            backRow.setMaximumSize(new Dimension(Integer.MAX_VALUE, 38));
            backRow.add(back);
            panel.add(backRow);
        }
        panel.add(Box.createVerticalStrut(14));

        Runnable run = () -> {
            msg.setText(" ");
            String fullName = name.getText().trim().replaceAll("\\s+", " ");
            String em = email.getText().trim().toLowerCase(Locale.ROOT);
            String pass = new String(pw.getPassword());

            if (register) {
                if (fullName.isEmpty()) {
                    msg.setText("Please enter your full name.");
                    name.requestFocusInWindow();
                    return;
                }
                if (fullName.length() > 60) {
                    msg.setText("Full name must be 60 characters or fewer.");
                    name.requestFocusInWindow();
                    return;
                }
            }
            if (em.isEmpty()) {
                msg.setText("Please enter your email address.");
                email.requestFocusInWindow();
                return;
            }
            if (!EMAIL.matcher(em).matches()) {
                msg.setText("Enter a valid email address (for example name@example.com).");
                email.requestFocusInWindow();
                return;
            }
            if (pass.isEmpty()) {
                msg.setText("Please enter your password.");
                pw.requestFocusInWindow();
                return;
            }

            if (register) {
                if (pass.length() < 6) {
                    msg.setText("Password must contain at least 6 characters.");
                    pw.requestFocusInWindow();
                    return;
                }
                if (!pass.equals(new String(confirm.getPassword()))) {
                    msg.setText("The two passwords do not match.");
                    confirm.requestFocusInWindow();
                    return;
                }
                if (findUser(em) != null) {
                    msg.setText("An account with this email already exists.");
                    return;
                }
                User user = new User(fullName, em, hash(pass));
                try {
                    appendLine(USERS_FILE, encode(user.name) + "|" + encode(user.email) + "|" + user.passwordHash);
                } catch (RuntimeException ex) {
                    msg.setText("Could not save your account. Check the storage folder permissions.");
                    return;
                }
                setHidden(user.email, false);
                currentUser = user;
                loadClasses();
                showDashboard();
            } else {
                User user = findUser(em);
                if (user == null || !user.passwordHash.equals(hash(pass))) {
                    msg.setText("Email or password is incorrect.");
                    return;
                }
                setHidden(user.email, rememberBox != null && !rememberBox.isSelected());
                currentUser = user;
                loadClasses();
                showDashboard();
            }
        };

        submit.addActionListener(e -> run.run());
        for (JTextField t : new JTextField[]{name, email, pw, confirm}) {
            t.addActionListener(e -> run.run());
        }

        JPanel switchRow = new JPanel(new FlowLayout(FlowLayout.CENTER, 4, 0));
        switchRow.setOpaque(false);
        switchRow.setAlignmentX(Component.LEFT_ALIGNMENT);
        switchRow.setMaximumSize(new Dimension(Integer.MAX_VALUE, 30));
        JLabel prompt = new JLabel(register ? "Already have an account?" : "Don't have an account?");
        prompt.setForeground(G_MUTED);
        prompt.setFont(f(Font.PLAIN, 13));
        JButton link = linkButton(register ? "Log in" : "Register");
        link.setForeground(G_EMERALD_700);
        switchRow.add(prompt);
        switchRow.add(link);
        panel.add(switchRow);

        form.panel = panel;
        form.submit = submit;
        form.switchLink = link;
        form.focus = (preset != null && !register) ? pw : (register ? name : email);
        return form;
    }

    // ==================================================================
    // PREVIOUS STUDENT PROFILES ("Welcome back" screen)
    // ==================================================================

    /** Shown at start-up and after logout. Falls through to login when nobody is saved yet. */
    private void showProfiles() {
        currentUser = null;
        classes.clear();
        List<User> list = visibleProfiles();
        if (list.isEmpty()) {
            showLogin(null);
            return;
        }
        GreenBackdrop root = new GreenBackdrop();
        root.setLayout(new GridBagLayout());
        root.add(buildProfilesWindow(list));
        setContentPane(root);
        revalidate();
        repaint();
        setVisible(true);
    }

    private JPanel buildProfilesWindow(List<User> list) {
        WindowCard card = new WindowCard();
        card.setLayout(new BoxLayout(card, BoxLayout.Y_AXIS));
        card.setBorder(new EmptyBorder(WindowCard.SHADOW + 24, WindowCard.SHADOW + 28,
                WindowCard.SHADOW + 56, WindowCard.SHADOW + 28));

        Emblem emblem = new Emblem();
        emblem.setAlignmentX(Component.CENTER_ALIGNMENT);
        JLabel title = new JLabel("SchedGuard");
        title.setFont(f(Font.BOLD, 28));
        title.setForeground(G_FOREST_900);
        title.setAlignmentX(Component.CENTER_ALIGNMENT);
        JLabel tagline = new JLabel("Plan  \u2022  Organize  \u2022  Succeed");
        tagline.setFont(f(Font.BOLD, 13));
        tagline.setForeground(G_FOREST_800);
        tagline.setAlignmentX(Component.CENTER_ALIGNMENT);

        // --- panel with the saved profiles
        JPanel panel = new RoundedPanel(new Color(255, 255, 255, 235), new Color(0xcd, 0xe7, 0xd6), 16);
        panel.setLayout(new BoxLayout(panel, BoxLayout.Y_AXIS));
        panel.setBorder(new EmptyBorder(14, 14, 14, 14));
        panel.setAlignmentX(Component.CENTER_ALIGNMENT);

        JLabel heading = new JLabel("Previous Student Profiles");
        heading.setFont(f(Font.BOLD, 13));
        heading.setForeground(G_FOREST_900);
        JLabel count = new JLabel(list.size() + " saved");
        count.setFont(f(Font.BOLD, 11));
        count.setForeground(G_EMERALD_700);
        count.setOpaque(true);
        count.setBackground(G_MINT_100);
        count.setBorder(new EmptyBorder(2, 9, 2, 9));
        JPanel header = new JPanel(new BorderLayout());
        header.setOpaque(false);
        header.setAlignmentX(Component.LEFT_ALIGNMENT);
        header.setMaximumSize(new Dimension(Integer.MAX_VALUE, 26));
        header.add(heading, BorderLayout.WEST);
        header.add(count, BorderLayout.EAST);
        panel.add(header);
        panel.add(Box.createVerticalStrut(10));

        JPanel rows = new JPanel();
        rows.setOpaque(false);
        rows.setLayout(new BoxLayout(rows, BoxLayout.Y_AXIS));
        for (User u : list) {
            rows.add(new ProfileCard(u, classCountFor(u.email),
                    () -> showLogin(u), () -> confirmDeleteProfile(u)));
            rows.add(Box.createVerticalStrut(9));
        }
        JScrollPane scroll = new JScrollPane(rows, ScrollPaneConstants.VERTICAL_SCROLLBAR_AS_NEEDED,
                ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);
        scroll.setBorder(null);
        scroll.setOpaque(false);
        scroll.getViewport().setOpaque(false);
        scroll.getVerticalScrollBar().setUnitIncrement(18);
        scroll.setAlignmentX(Component.LEFT_ALIGNMENT);
        int listHeight = Math.min(250, list.size() * 69);
        scroll.setPreferredSize(new Dimension(300, listHeight));
        scroll.setMaximumSize(new Dimension(Integer.MAX_VALUE, listHeight));
        panel.add(scroll);

        // --- actions
        GradientPillButton another = new GradientPillButton("+  Sign in with Another Account");
        another.setFont(f(Font.BOLD, 14));
        another.setPreferredSize(new Dimension(300, 46));
        another.setMaximumSize(new Dimension(Integer.MAX_VALUE, 46));
        another.setAlignmentX(Component.CENTER_ALIGNMENT);
        another.addActionListener(e -> showLogin(null));

        OutlinePillButton exit = new OutlinePillButton("Exit");
        exit.setPreferredSize(new Dimension(190, 38));
        exit.setMaximumSize(new Dimension(190, 38));
        exit.setAlignmentX(Component.CENTER_ALIGNMENT);
        exit.addActionListener(e -> {
            dispose();
            System.exit(0);
        });

        card.add(emblem);
        card.add(Box.createVerticalStrut(4));
        card.add(title);
        card.add(Box.createVerticalStrut(4));
        card.add(tagline);
        card.add(Box.createVerticalStrut(18));
        card.add(panel);
        card.add(Box.createVerticalStrut(16));
        card.add(another);
        card.add(Box.createVerticalStrut(10));
        card.add(exit);
        card.setPreferredSize(new Dimension(490 + WindowCard.SHADOW * 2, card.getPreferredSize().height));
        return card;
    }

    /** Permanently removes an account and all of its classes, after the person confirms. */
    private void confirmDeleteProfile(User u) {
        Object[] options = {"Delete", "Cancel"};
        int choice = JOptionPane.showOptionDialog(this,
                "<html><body style='width:280px'>Permanently delete <b>" + escapeHtml(u.name)
                        + "</b>'s account and all of their classes from this computer?<br><br>"
                        + "This cannot be undone.</body></html>",
                "Delete account", JOptionPane.DEFAULT_OPTION, JOptionPane.WARNING_MESSAGE,
                null, options, options[1]);
        if (choice != 0) {
            return;
        }
        if (!deleteUser(u.email)) {
            error("Could not delete this account. Check the storage folder permissions.");
        }
        showProfiles();
    }

    private static String initialsOf(String name) {
        String[] parts = name.trim().split("\\s+");
        StringBuilder sb = new StringBuilder();
        for (String part : parts) {
            if (!part.isEmpty() && sb.length() < 2) {
                sb.append(Character.toUpperCase(part.charAt(0)));
            }
        }
        return sb.length() == 0 ? "?" : sb.toString();
    }

    private static Color avatarColor(String email) {
        Color[] palette = {
                new Color(0x16, 0xa3, 0x4a), new Color(0x0d, 0x94, 0x88), new Color(0x15, 0x80, 0x3d),
                new Color(0x08, 0x91, 0xb2), new Color(0x65, 0xa3, 0x0d), new Color(0x04, 0x78, 0x57)
        };
        return palette[Math.floorMod(email.toLowerCase(Locale.ROOT).hashCode(), palette.length)];
    }

    // ---- "Remember Me" decides whether a profile shows on the Welcome back screen

    private static boolean isHidden(String email) {
        return PREFS.get("hiddenProfiles", ",").contains("," + encode(email.toLowerCase(Locale.ROOT)) + ",");
    }

    private static void setHidden(String email, boolean hide) {
        String token = "," + encode(email.toLowerCase(Locale.ROOT)) + ",";
        String cur = PREFS.get("hiddenProfiles", ",");
        cur = cur.replace(token, ",");
        if (hide) {
            cur = cur + token.substring(1);
        }
        PREFS.put("hiddenProfiles", cur);
    }

    private List<User> allUsers() {
        List<User> out = new ArrayList<>();
        if (!USERS_FILE.exists()) {
            return out;
        }
        try (BufferedReader reader = new BufferedReader(new FileReader(USERS_FILE))) {
            String line;
            while ((line = reader.readLine()) != null) {
                String[] data = line.split("\\|", -1);
                if (data.length == 3) {
                    try {
                        out.add(new User(decode(data[0]), decode(data[1]), data[2]));
                    } catch (IllegalArgumentException ignored) {
                        // skip a damaged record
                    }
                }
            }
        } catch (IOException ex) {
            error("Could not read account data.");
        }
        return out;
    }

    private List<User> visibleProfiles() {
        List<User> out = new ArrayList<>();
        for (User u : allUsers()) {
            if (!isHidden(u.email)) {
                out.add(u);
            }
        }
        return out;
    }

    private int classCountFor(String email) {
        int n = 0;
        if (!CLASSES_FILE.exists()) {
            return 0;
        }
        try (BufferedReader reader = new BufferedReader(new FileReader(CLASSES_FILE))) {
            String line;
            while ((line = reader.readLine()) != null) {
                String[] data = line.split("\\|", -1);
                try {
                    if (data.length == 10 && decode(data[0]).equalsIgnoreCase(email)) {
                        n++;
                    }
                } catch (IllegalArgumentException ignored) {
                }
            }
        } catch (IOException ignored) {
        }
        return n;
    }

    /** Deletes the account and every class saved for it. */
    private boolean deleteUser(String email) {
        boolean ok = true;
        if (USERS_FILE.exists()) {
            ok &= rewriteWithout(USERS_FILE, 3, 1, email);
        }
        if (CLASSES_FILE.exists()) {
            ok &= rewriteWithout(CLASSES_FILE, 10, 0, email);
        }
        setHidden(email, false);
        return ok;
    }

    /** Rewrites a '|' separated file, dropping records whose email column matches. */
    private static boolean rewriteWithout(File file, int columns, int emailColumn, String email) {
        List<String> keep = new ArrayList<>();
        try (BufferedReader reader = new BufferedReader(new FileReader(file))) {
            String line;
            while ((line = reader.readLine()) != null) {
                String[] data = line.split("\\|", -1);
                boolean drop = false;
                if (data.length == columns) {
                    try {
                        drop = decode(data[emailColumn]).equalsIgnoreCase(email);
                    } catch (IllegalArgumentException ignored) {
                    }
                }
                if (!drop) {
                    keep.add(line);
                }
            }
        } catch (IOException ex) {
            return false;
        }
        try (PrintWriter writer = new PrintWriter(new FileWriter(file))) {
            keep.forEach(writer::println);
        } catch (IOException ex) {
            return false;
        }
        return true;
    }

    private JLabel eyeToggle(JPasswordField field) {
        JLabel eye = new JLabel(Icons.of("eye", 18, G_MUTED));
        eye.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        eye.setToolTipText("Show / hide password");
        final char defaultEcho = field.getEchoChar();
        eye.addMouseListener(new MouseAdapter() {
            boolean shown = false;

            @Override
            public void mouseClicked(MouseEvent e) {
                shown = !shown;
                field.setEchoChar(shown ? (char) 0 : defaultEcho);
                eye.setIcon(Icons.of(shown ? "eyeoff" : "eye", 18, G_MUTED));
            }
        });
        return eye;
    }

    /** Lets a user set a new password after confirming their registered name. */
    private void showForgotPassword(String prefillEmail) {
        JDialog dialog = new JDialog(this, "Reset Password", true);

        JPanel form = new JPanel();
        form.setBackground(Color.WHITE);
        form.setLayout(new BoxLayout(form, BoxLayout.Y_AXIS));
        form.setBorder(new EmptyBorder(22, 26, 22, 26));

        JLabel title = new JLabel("Reset your password");
        title.setFont(f(Font.BOLD, 20));
        title.setForeground(NAVY);
        title.setAlignmentX(Component.LEFT_ALIGNMENT);
        JLabel note = new JLabel("<html><body style='width:320px'>Enter your account email and the full name "
                + "you registered with, then choose a new password.</body></html>");
        note.setForeground(MUTED);
        note.setFont(f(Font.PLAIN, 12));
        note.setAlignmentX(Component.LEFT_ALIGNMENT);

        HintField email = new HintField("name@example.com");
        email.setText(prefillEmail);
        HintField fullName = new HintField("Full name used at registration");
        HintPassword pw = new HintPassword("At least 6 characters");
        HintPassword pw2 = new HintPassword("Re-enter new password");
        styleField(email);
        styleField(fullName);
        styleField(pw);
        styleField(pw2);

        JLabel msg = new JLabel(" ");
        msg.setForeground(DANGER);
        msg.setFont(f(Font.PLAIN, 12));
        msg.setAlignmentX(Component.LEFT_ALIGNMENT);

        FlatButton ok = new FlatButton("Update Password");
        ok.setColors(BLUE, BLUE_DARK);
        ok.setForeground(Color.WHITE);
        ok.setFont(f(Font.BOLD, 14));
        ok.setPreferredSize(new Dimension(200, 42));
        ok.setMaximumSize(new Dimension(Integer.MAX_VALUE, 42));
        ok.setAlignmentX(Component.LEFT_ALIGNMENT);

        ok.addActionListener(e -> {
            String em = email.getText().trim().toLowerCase(Locale.ROOT);
            String pass = new String(pw.getPassword());
            User user = EMAIL.matcher(em).matches() ? findUser(em) : null;
            if (user == null
                    || !user.name.trim().equalsIgnoreCase(fullName.getText().trim().replaceAll("\\s+", " "))) {
                msg.setText("We couldn't match that email and name.");
                return;
            }
            if (pass.length() < 6) {
                msg.setText("Password must contain at least 6 characters.");
                return;
            }
            if (!pass.equals(new String(pw2.getPassword()))) {
                msg.setText("The two passwords do not match.");
                return;
            }
            if (!updateUser(em, null, hash(pass))) {
                msg.setText("Could not save the new password.");
                return;
            }
            dialog.dispose();
            info("Password updated. You can now log in.");
        });

        form.add(title);
        form.add(Box.createVerticalStrut(6));
        form.add(note);
        form.add(Box.createVerticalStrut(14));
        form.add(labeled("Email address", false, email));
        form.add(Box.createVerticalStrut(8));
        form.add(labeled("Full name", false, fullName));
        form.add(Box.createVerticalStrut(8));
        form.add(labeled("New password", false, pw));
        form.add(Box.createVerticalStrut(8));
        form.add(labeled("Confirm new password", false, pw2));
        form.add(Box.createVerticalStrut(6));
        form.add(msg);
        form.add(Box.createVerticalStrut(8));
        form.add(ok);

        dialog.setContentPane(form);
        dialog.getRootPane().setDefaultButton(ok);
        dialog.pack();
        dialog.setResizable(false);
        dialog.setLocationRelativeTo(this);
        dialog.setVisible(true);
    }

    // ==================================================================
    // USER + CLASS DATA (plain files in ~/.student-scheduler)
    // ==================================================================

    private User findUser(String email) {
        if (!USERS_FILE.exists()) {
            return null;
        }
        try (BufferedReader reader = new BufferedReader(new FileReader(USERS_FILE))) {
            String line;
            while ((line = reader.readLine()) != null) {
                String[] data = line.split("\\|", -1);
                if (data.length == 3 && decode(data[1]).equalsIgnoreCase(email)) {
                    return new User(decode(data[0]), decode(data[1]), data[2]);
                }
            }
        } catch (IOException | IllegalArgumentException ex) {
            error("Could not read account data.");
        }
        return null;
    }

    /** Updates a stored account. A null name or hash means "keep as is". */
    private boolean updateUser(String email, String newName, String newHash) {
        List<String> lines = new ArrayList<>();
        try (BufferedReader reader = new BufferedReader(new FileReader(USERS_FILE))) {
            String line;
            while ((line = reader.readLine()) != null) {
                String[] data = line.split("\\|", -1);
                if (data.length == 3 && decode(data[1]).equalsIgnoreCase(email)) {
                    lines.add((newName == null ? data[0] : encode(newName)) + "|"
                            + data[1] + "|" + (newHash == null ? data[2] : newHash));
                } else {
                    lines.add(line);
                }
            }
        } catch (IOException | IllegalArgumentException ex) {
            return false;
        }
        try (PrintWriter writer = new PrintWriter(new FileWriter(USERS_FILE))) {
            lines.forEach(writer::println);
        } catch (IOException ex) {
            return false;
        }
        return true;
    }

    private void loadClasses() {
        classes.clear();
        if (!CLASSES_FILE.exists()) {
            return;
        }
        int skipped = 0;
        try (BufferedReader reader = new BufferedReader(new FileReader(CLASSES_FILE))) {
            String line;
            while ((line = reader.readLine()) != null) {
                String[] data = line.split("\\|", -1);
                try {
                    if (data.length == 10 && decode(data[0]).equals(currentUser.email)) {
                        classes.add(new ClassItem(
                                UUID.fromString(data[1]), decode(data[2]), decode(data[3]),
                                decode(data[4]), decode(data[5]), decode(data[6]),
                                decode(data[7]), decode(data[8]), decode(data[9])));
                    }
                } catch (RuntimeException badLine) {
                    skipped++; // one damaged record must not hide the others
                }
            }
        } catch (IOException ex) {
            error("Could not read your saved schedule.");
        }
        if (skipped > 0) {
            error(skipped + " saved class record(s) were damaged and could not be loaded.");
        }
    }

    private void saveClasses() {
        List<String> lines = new ArrayList<>();
        if (CLASSES_FILE.exists()) {
            try (BufferedReader reader = new BufferedReader(new FileReader(CLASSES_FILE))) {
                String line;
                while ((line = reader.readLine()) != null) {
                    String[] data = line.split("\\|", -1);
                    try {
                        if (data.length == 10 && !decode(data[0]).equals(currentUser.email)) {
                            lines.add(line); // keep other accounts' classes
                        }
                    } catch (IllegalArgumentException ignored) {
                    }
                }
            } catch (IOException ignored) {
            }
        }
        for (ClassItem item : classes) {
            lines.add(encode(currentUser.email) + "|" + item.id + "|" + encode(item.code) + "|"
                    + encode(item.name) + "|" + encode(item.day) + "|" + encode(item.start) + "|"
                    + encode(item.end) + "|" + encode(item.room) + "|" + encode(item.instructor)
                    + "|" + encode(item.type));
        }
        try (PrintWriter writer = new PrintWriter(new FileWriter(CLASSES_FILE))) {
            lines.forEach(writer::println);
        } catch (IOException ex) {
            error("Could not save schedule.");
        }
    }

    // ==================================================================
    // APP SHELL (sidebar + pages)
    // ==================================================================

    private void showDashboard() {
        JPanel root = new JPanel(new BorderLayout());
        root.setBackground(BG);
        root.add(buildSidebar(), BorderLayout.WEST);

        cardLayout = new CardLayout();
        mainCards = new JPanel(cardLayout);
        mainCards.setBackground(BG);
        mainCards.add(buildDashboardPage(), "Dashboard");
        mainCards.add(buildClassesPage(), "My Classes");
        mainCards.add(buildSearchPage(), "Search");
        mainCards.add(buildReportsPage(), "Reports");
        mainCards.add(buildSettingsPage(), "Settings");
        mainCards.add(buildAboutPage(), "About");
        root.add(mainCards, BorderLayout.CENTER);

        setContentPane(root);
        navigate("Dashboard");
        revalidate();
        repaint();
    }

    private JPanel buildSidebar() {
        JPanel side = new JPanel();
        side.setBackground(NAVY);
        side.setPreferredSize(new Dimension(236, 0));
        side.setBorder(new EmptyBorder(28, 14, 18, 14));
        side.setLayout(new BoxLayout(side, BoxLayout.Y_AXIS));

        JPanel logo = new JPanel();
        logo.setOpaque(false);
        logo.setLayout(new BoxLayout(logo, BoxLayout.Y_AXIS));
        logo.setAlignmentX(Component.LEFT_ALIGNMENT);
        logo.setMaximumSize(new Dimension(Integer.MAX_VALUE, 130));
        JLabel cap = new JLabel(Icons.of("cap", 46, Color.WHITE));
        cap.setAlignmentX(Component.CENTER_ALIGNMENT);
        JLabel l1 = new JLabel("STUDENT");
        JLabel l2 = new JLabel("SCHEDULER");
        for (JLabel l : new JLabel[]{l1, l2}) {
            l.setFont(f(Font.BOLD, 20));
            l.setForeground(Color.WHITE);
            l.setAlignmentX(Component.CENTER_ALIGNMENT);
        }
        logo.add(cap);
        logo.add(Box.createVerticalStrut(8));
        logo.add(l1);
        logo.add(l2);
        side.add(logo);
        side.add(Box.createVerticalStrut(30));

        navButtons.clear();
        addNav(side, "Dashboard", "home");
        addNav(side, "My Classes", "calendar");
        addNav(side, "Search", "search");
        addNav(side, "Reports", "chart");
        addNav(side, "Settings", "gear");
        addNav(side, "About", "info");

        side.add(Box.createVerticalGlue());

        FlatButton logout = navStyle(new FlatButton("Logout"), "logout");
        logout.setColors(null, NAV_HOVER);
        logout.addActionListener(e -> showProfiles());
        side.add(logout);
        return side;
    }

    private void addNav(JPanel side, String page, String icon) {
        FlatButton b = navStyle(new FlatButton(page), icon);
        b.addActionListener(e -> navigate(page));
        navButtons.put(page, b);
        side.add(b);
        side.add(Box.createVerticalStrut(4));
    }

    private FlatButton navStyle(FlatButton b, String icon) {
        b.setIcon(Icons.of(icon, 19, Color.WHITE));
        b.setIconTextGap(14);
        b.setForeground(Color.WHITE);
        b.setFont(f(Font.PLAIN, 14));
        b.setHorizontalAlignment(SwingConstants.LEFT);
        b.setBorder(new EmptyBorder(11, 16, 11, 12));
        b.setAlignmentX(Component.LEFT_ALIGNMENT);
        b.setMaximumSize(new Dimension(Integer.MAX_VALUE, 44));
        b.setPreferredSize(new Dimension(200, 44));
        return b;
    }

    private void navigate(String page) {
        activePage = page;
        for (Map.Entry<String, FlatButton> e : navButtons.entrySet()) {
            boolean active = e.getKey().equals(page);
            e.getValue().setColors(active ? BLUE : null, active ? BLUE : NAV_HOVER);
        }
        cardLayout.show(mainCards, page);
        switch (page) {
            case "Dashboard": refreshDashboard(); break;
            case "My Classes": refreshClassTable(); break;
            case "Search": refreshSearchResults(); break;
            case "Reports": refreshReports(); break;
            case "Settings": refreshSettings(); break;
            default: break;
        }
    }

    private void refreshAllPages() {
        refreshDashboard();
        refreshClassTable();
        refreshSearchResults();
        refreshReports();
    }

    // ==================================================================
    // DASHBOARD
    // ==================================================================

    private JPanel buildDashboardPage() {
        JPanel page = new JPanel(new BorderLayout(0, 16));
        page.setBackground(BG);
        page.setBorder(new EmptyBorder(22, 26, 22, 26));

        // --- header row: welcome on the left, week picker / user / add on the right
        JPanel headerRow = new JPanel(new BorderLayout());
        headerRow.setOpaque(false);

        JPanel welcome = new JPanel();
        welcome.setOpaque(false);
        welcome.setLayout(new BoxLayout(welcome, BoxLayout.Y_AXIS));
        JLabel hello = new JLabel("Welcome, " + currentUser.name + "!");
        hello.setFont(f(Font.BOLD, 26));
        hello.setForeground(NAVY);
        JLabel helloSub = new JLabel("Here's your class schedule for the week.");
        helloSub.setFont(f(Font.PLAIN, 14));
        helloSub.setForeground(MUTED);
        welcome.add(hello);
        welcome.add(Box.createVerticalStrut(4));
        welcome.add(helloSub);
        headerRow.add(welcome, BorderLayout.WEST);

        JPanel right = new JPanel();
        right.setOpaque(false);
        right.setLayout(new BoxLayout(right, BoxLayout.Y_AXIS));
        JPanel row1 = new JPanel(new FlowLayout(FlowLayout.RIGHT, 14, 0));
        row1.setOpaque(false);
        row1.add(buildWeekSelector());
        row1.add(buildUserChip());
        JPanel row2 = new JPanel(new FlowLayout(FlowLayout.RIGHT, 0, 0));
        row2.setOpaque(false);
        row2.add(addClassButton());
        right.add(row1);
        right.add(Box.createVerticalStrut(8));
        right.add(row2);
        headerRow.add(right, BorderLayout.EAST);

        // --- stat cards
        totalValue = new JLabel("0");
        statusValue = new JLabel("Ready to plan");
        statusNote = new JLabel("Your schedule is complete");
        nextValue = new JLabel("Add your first class");
        nextNote = new JLabel("Use Add Class to get started");

        JPanel stats = new JPanel(new GridLayout(1, 3, 16, 0));
        stats.setOpaque(false);
        stats.add(statCard("TOTAL CLASSES", totalValue, new JLabel("Classes you have added")));
        stats.add(statCard("SCHEDULE STATUS", statusValue, statusNote));
        stats.add(statCard("NEXT STEP", nextValue, nextNote));
        stats.setPreferredSize(new Dimension(100, 104));
        stats.setMaximumSize(new Dimension(Integer.MAX_VALUE, 104));

        JPanel top = new JPanel();
        top.setOpaque(false);
        top.setLayout(new BoxLayout(top, BoxLayout.Y_AXIS));
        headerRow.setAlignmentX(Component.LEFT_ALIGNMENT);
        stats.setAlignmentX(Component.LEFT_ALIGNMENT);
        top.add(headerRow);
        top.add(Box.createVerticalStrut(18));
        top.add(stats);

        // --- schedule card with the time-grid calendar
        JPanel card = card();
        card.setLayout(new BorderLayout(0, 12));

        JPanel cardHead = new JPanel();
        cardHead.setOpaque(false);
        cardHead.setLayout(new BoxLayout(cardHead, BoxLayout.Y_AXIS));
        JLabel st = new JLabel("My Schedule");
        st.setFont(f(Font.BOLD, 20));
        st.setForeground(NAVY);
        JLabel ss = new JLabel("Your weekly classes will appear here after you add them. Click a class to edit it.");
        ss.setFont(f(Font.PLAIN, 13));
        ss.setForeground(MUTED);
        cardHead.add(st);
        cardHead.add(Box.createVerticalStrut(3));
        cardHead.add(ss);
        card.add(cardHead, BorderLayout.NORTH);

        weekCalendar = new WeekCalendar();
        weekCalendar.setListener(this::openClassDialog);
        JScrollPane scroll = new JScrollPane(weekCalendar);
        scroll.setColumnHeaderView(weekCalendar.header);
        scroll.setBorder(new LineBorder(LINE));
        scroll.getViewport().setBackground(Color.WHITE);
        scroll.getVerticalScrollBar().setUnitIncrement(18);
        card.add(scroll, BorderLayout.CENTER);

        emptyHint = new JLabel("No classes yet. Click + Add Class to create your first schedule entry.",
                SwingConstants.CENTER);
        emptyHint.setForeground(MUTED);
        card.add(emptyHint, BorderLayout.SOUTH);

        page.add(top, BorderLayout.NORTH);
        page.add(card, BorderLayout.CENTER);
        return page;
    }

    private FlatButton addClassButton() {
        FlatButton add = new FlatButton("+  Add Class");
        add.setColors(BLUE, BLUE_DARK);
        add.setForeground(Color.WHITE);
        add.setFont(f(Font.BOLD, 14));
        add.setPreferredSize(new Dimension(130, 40));
        add.addActionListener(e -> openClassDialog(null));
        return add;
    }

    private JPanel buildWeekSelector() {
        JPanel sel = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        sel.setBackground(Color.WHITE);
        sel.setBorder(new CompoundBorder(new LineBorder(FIELD_LINE, 1, true), new EmptyBorder(5, 10, 5, 6)));

        weekRangeLabel = new JLabel();
        weekRangeLabel.setFont(f(Font.BOLD, 13));
        weekRangeLabel.setForeground(NAVY);
        weekRangeLabel.setIcon(Icons.of("calendar", 18, NAVY));
        weekRangeLabel.setIconTextGap(10);

        FlatButton prev = chevron("prev", "Previous week");
        FlatButton next = chevron("next", "Next week");
        prev.addActionListener(e -> {
            weekStart = weekStart.minusWeeks(1);
            refreshDashboard();
        });
        next.addActionListener(e -> {
            weekStart = weekStart.plusWeeks(1);
            refreshDashboard();
        });
        FlatButton today = new FlatButton("Today");
        today.setColors(null, new Color(232, 240, 253));
        today.setForeground(BLUE);
        today.setFont(f(Font.BOLD, 12));
        today.setBorder(new EmptyBorder(0, 4, 0, 4));
        today.setPreferredSize(new Dimension(60, 28));
        today.addActionListener(e -> {
            weekStart = mondayOf(LocalDate.now());
            refreshDashboard();
        });

        sel.add(weekRangeLabel);
        sel.add(prev);
        sel.add(next);
        sel.add(today);
        return sel;
    }

    private FlatButton chevron(String icon, String tip) {
        FlatButton b = new FlatButton("");
        b.setIcon(Icons.of(icon, 16, NAVY));
        b.setColors(null, new Color(232, 240, 253));
        b.setPreferredSize(new Dimension(28, 28));
        b.setToolTipText(tip);
        return b;
    }

    private JPanel buildUserChip() {
        JPanel chip = new JPanel(new BorderLayout(10, 0));
        chip.setOpaque(false);
        chip.add(new Avatar(initials(currentUser.name)), BorderLayout.WEST);

        JPanel text = new JPanel();
        text.setOpaque(false);
        text.setLayout(new BoxLayout(text, BoxLayout.Y_AXIS));
        JLabel n = new JLabel(currentUser.name);
        n.setFont(f(Font.BOLD, 13));
        n.setForeground(NAVY);
        JLabel e = new JLabel(currentUser.email);
        e.setFont(f(Font.PLAIN, 11));
        e.setForeground(MUTED);
        text.add(Box.createVerticalGlue());
        text.add(n);
        text.add(e);
        text.add(Box.createVerticalGlue());
        chip.add(text, BorderLayout.CENTER);
        return chip;
    }

    private void refreshDashboard() {
        if (weekCalendar == null) {
            return;
        }
        weekCalendar.setData(classes, weekStart);
        weekRangeLabel.setText(weekStart.format(DateTimeFormatter.ofPattern("MMM d", Locale.ENGLISH))
                + " \u2013 " + weekStart.plusDays(6).format(DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.ENGLISH)));

        totalValue.setText(String.valueOf(classes.size()));

        int conflicts = countConflicts();
        if (classes.isEmpty()) {
            statusValue.setText("Getting started");
            statusNote.setText("Your schedule is empty");
        } else if (conflicts > 0) {
            statusValue.setText("Needs attention");
            statusNote.setText(conflicts + (conflicts == 1 ? " overlapping pair of classes" : " overlapping pairs of classes"));
        } else {
            statusValue.setText("Ready to plan");
            statusNote.setText("Your schedule has no time conflicts");
        }

        LocalDateTime now = LocalDateTime.now();
        ClassItem next = null;
        LocalDateTime nextWhen = null;
        for (ClassItem item : classes) {
            LocalDateTime when = nextOccurrence(item, now);
            if (nextWhen == null || when.isBefore(nextWhen)) {
                next = item;
                nextWhen = when;
            }
        }
        if (next == null) {
            nextValue.setText("Add your first class");
            nextNote.setText("Use Add Class to get started");
        } else {
            nextValue.setText(next.name);
            String when;
            if (nextWhen.toLocalDate().equals(now.toLocalDate())) {
                when = "Today";
            } else if (nextWhen.toLocalDate().equals(now.toLocalDate().plusDays(1))) {
                when = "Tomorrow";
            } else {
                when = next.day.substring(0, 3);
            }
            nextNote.setText(when + " at " + next.start
                    + (next.roomLabel().isEmpty() ? "" : " \u00b7 " + next.roomLabel()));
        }
        emptyHint.setVisible(classes.isEmpty());
    }

    private static LocalDateTime nextOccurrence(ClassItem item, LocalDateTime now) {
        DayOfWeek dow = DayOfWeek.of(DAYS.indexOf(item.day) + 1);
        LocalDateTime when = now.toLocalDate().with(TemporalAdjusters.nextOrSame(dow)).atTime(item.startT);
        return when.isBefore(now) ? when.plusWeeks(1) : when;
    }

    private int countConflicts() {
        int n = 0;
        for (int i = 0; i < classes.size(); i++) {
            for (int j = i + 1; j < classes.size(); j++) {
                if (classes.get(i).overlaps(classes.get(j))) {
                    n++;
                }
            }
        }
        return n;
    }

    // ==================================================================
    // MY CLASSES
    // ==================================================================

    private JPanel buildClassesPage() {
        JPanel page = pagePanel();
        page.add(pageHeader("My Classes", "Add, edit, or delete your class entries.", addClassButton()),
                BorderLayout.NORTH);

        tableModel = new DefaultTableModel(
                new String[]{"Subject Code", "Subject Name", "Day", "Start Time", "End Time", "Room",
                        "Instructor", "Type"}, 0) {
            @Override
            public boolean isCellEditable(int row, int col) {
                return false;
            }
        };
        classTable = new JTable(tableModel);
        styleTable(classTable);
        classTable.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                if (e.getClickCount() == 2) {
                    editSelected();
                }
            }
        });
        JPanel tableCard = card();
        tableCard.setLayout(new BorderLayout());
        tableCard.setBorder(new LineBorder(LINE, 1, true));
        tableCard.add(tableScroll(classTable), BorderLayout.CENTER);
        page.add(tableCard, BorderLayout.CENTER);

        JPanel bottom = new JPanel(new BorderLayout());
        bottom.setOpaque(false);
        JPanel actions = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 0));
        actions.setOpaque(false);
        FlatButton edit = new FlatButton("Edit");
        edit.setColors(BLUE, BLUE_DARK);
        edit.setForeground(Color.WHITE);
        edit.setFont(f(Font.BOLD, 13));
        edit.setPreferredSize(new Dimension(96, 38));
        FlatButton delete = new FlatButton("Delete");
        delete.setColors(DANGER, new Color(190, 40, 56));
        delete.setForeground(Color.WHITE);
        delete.setFont(f(Font.BOLD, 13));
        delete.setPreferredSize(new Dimension(96, 38));
        edit.addActionListener(e -> editSelected());
        delete.addActionListener(e -> deleteSelected());
        actions.add(edit);
        actions.add(delete);
        classCountLabel = new JLabel();
        classCountLabel.setForeground(MUTED);
        bottom.add(actions, BorderLayout.WEST);
        bottom.add(classCountLabel, BorderLayout.EAST);
        page.add(bottom, BorderLayout.SOUTH);
        return page;
    }

    private void refreshClassTable() {
        if (tableModel == null) {
            return;
        }
        tableRows.clear();
        tableRows.addAll(sortedClasses(classes));
        tableModel.setRowCount(0);
        for (ClassItem item : tableRows) {
            tableModel.addRow(item.toRow());
        }
        classCountLabel.setText(classes.size() + (classes.size() == 1 ? " class total" : " classes total"));
    }

    private static List<ClassItem> sortedClasses(Collection<ClassItem> source) {
        List<ClassItem> list = new ArrayList<>(source);
        list.sort(Comparator.comparing((ClassItem c) -> c.code.toLowerCase(Locale.ROOT))
                .thenComparingInt(c -> DAYS.indexOf(c.day))
                .thenComparing(c -> c.startT));
        return list;
    }

    private void editSelected() {
        int row = classTable.getSelectedRow();
        if (row < 0) {
            info("Select a class in the table first.");
            return;
        }
        openClassDialog(tableRows.get(classTable.convertRowIndexToModel(row)));
    }

    private void deleteSelected() {
        int row = classTable.getSelectedRow();
        if (row < 0) {
            info("Select a class in the table first.");
            return;
        }
        ClassItem item = tableRows.get(classTable.convertRowIndexToModel(row));
        int answer = JOptionPane.showConfirmDialog(this,
                "Delete " + item.code + " - " + item.name + " (" + item.day + " " + item.start + ")?",
                "Confirm Delete", JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE);
        if (answer == JOptionPane.YES_OPTION) {
            classes.removeIf(c -> c.id.equals(item.id));
            saveClasses();
            refreshAllPages();
        }
    }

    // ==================================================================
    // SEARCH
    // ==================================================================

    private JPanel buildSearchPage() {
        JPanel page = pagePanel();
        page.add(pageHeader("Search Classes", "Find a class in your schedule.", null), BorderLayout.NORTH);

        JPanel body = new JPanel(new BorderLayout(0, 14));
        body.setOpaque(false);

        JPanel tools = card();
        tools.setLayout(new GridBagLayout());
        GridBagConstraints g = new GridBagConstraints();
        g.insets = new Insets(0, 0, 0, 12);
        g.anchor = GridBagConstraints.SOUTHWEST;

        searchBy = new JComboBox<>(new String[]{"Subject Name", "Subject Code", "Day", "Room", "Instructor", "Type"});
        styleCombo(searchBy);
        searchBy.setPreferredSize(new Dimension(190, 40));
        searchField = new HintField("Enter keyword...");
        styleField(searchField);
        searchField.setPreferredSize(new Dimension(300, 40));

        FlatButton search = new FlatButton("Search");
        search.setColors(BLUE, BLUE_DARK);
        search.setForeground(Color.WHITE);
        search.setFont(f(Font.BOLD, 13));
        search.setPreferredSize(new Dimension(100, 40));
        FlatButton clear = new FlatButton("Clear");
        clear.setColors(Color.WHITE, new Color(240, 245, 252));
        clear.setOutline(FIELD_LINE);
        clear.setForeground(TEXT);
        clear.setFont(f(Font.BOLD, 13));
        clear.setPreferredSize(new Dimension(90, 40));

        g.gridx = 0;
        g.gridy = 0;
        tools.add(smallLabel("Search by:"), g);
        g.gridx = 1;
        tools.add(smallLabel("Keyword:"), g);
        g.gridy = 1;
        g.gridx = 0;
        g.insets = new Insets(6, 0, 0, 12);
        tools.add(searchBy, g);
        g.gridx = 1;
        tools.add(searchField, g);
        g.gridx = 2;
        tools.add(search, g);
        g.gridx = 3;
        tools.add(clear, g);
        g.gridx = 4;
        g.weightx = 1;
        tools.add(Box.createHorizontalGlue(), g);

        searchTable = new JTable(new DefaultTableModel(
                new String[]{"Subject Code", "Subject Name", "Day", "Start Time", "End Time", "Room",
                        "Instructor", "Type"}, 0) {
            @Override
            public boolean isCellEditable(int row, int col) {
                return false;
            }
        });
        styleTable(searchTable);
        JPanel tableCard = card();
        tableCard.setLayout(new BorderLayout());
        tableCard.setBorder(new LineBorder(LINE, 1, true));
        tableCard.add(tableScroll(searchTable), BorderLayout.CENTER);

        JPanel bottom = new JPanel(new BorderLayout());
        bottom.setOpaque(false);
        FlatButton export = exportButton();
        export.addActionListener(e -> exportCsv(new ArrayList<>(searchRows)));
        searchCountLabel = new JLabel();
        searchCountLabel.setForeground(MUTED);
        JPanel left = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
        left.setOpaque(false);
        left.add(export);
        bottom.add(left, BorderLayout.WEST);
        bottom.add(searchCountLabel, BorderLayout.EAST);

        body.add(tools, BorderLayout.NORTH);
        body.add(tableCard, BorderLayout.CENTER);
        body.add(bottom, BorderLayout.SOUTH);
        page.add(body, BorderLayout.CENTER);

        search.addActionListener(e -> refreshSearchResults());
        clear.addActionListener(e -> {
            searchField.setText("");
            searchBy.setSelectedIndex(0);
            refreshSearchResults();
        });
        searchField.addActionListener(e -> refreshSearchResults());
        searchBy.addActionListener(e -> refreshSearchResults());
        searchField.getDocument().addDocumentListener(simpleListener(this::refreshSearchResults));
        return page;
    }

    private void refreshSearchResults() {
        if (searchField == null || searchTable == null) {
            return;
        }
        DefaultTableModel model = (DefaultTableModel) searchTable.getModel();
        model.setRowCount(0);
        searchRows.clear();

        String keyword = searchField.getText().trim().toLowerCase(Locale.ROOT);
        int mode = searchBy.getSelectedIndex();
        for (ClassItem item : sortedClasses(classes)) {
            String value;
            switch (mode) {
                case 1: value = item.code; break;
                case 2: value = item.day; break;
                case 3: value = item.room; break;
                case 4: value = item.instructor; break;
                case 5: value = item.type; break;
                default: value = item.name; break;
            }
            if (keyword.isEmpty() || value.toLowerCase(Locale.ROOT).contains(keyword)) {
                searchRows.add(item);
                model.addRow(item.toRow());
            }
        }
        int n = searchRows.size();
        searchCountLabel.setText(n + (n == 1 ? " result found." : " results found."));
    }

    // ==================================================================
    // REPORTS
    // ==================================================================

    private JPanel buildReportsPage() {
        reportsPage = pagePanel();
        return reportsPage;
    }

    private void refreshReports() {
        if (reportsPage == null) {
            return;
        }
        reportsPage.removeAll();
        reportsPage.add(pageHeader("Schedule Reports", "A summary of your classes.", null), BorderLayout.NORTH);

        int[] perDay = new int[7];
        Set<String> subjects = new HashSet<>();
        for (ClassItem c : classes) {
            perDay[DAYS.indexOf(c.day)]++;
            subjects.add(c.code.toUpperCase(Locale.ROOT));
        }
        int scheduledDays = 0;
        for (int n : perDay) {
            if (n > 0) {
                scheduledDays++;
            }
        }

        JPanel stats = new JPanel(new GridLayout(1, 3, 16, 0));
        stats.setOpaque(false);
        stats.setPreferredSize(new Dimension(100, 104));
        stats.add(statCard("TOTAL CLASSES", new JLabel(String.valueOf(classes.size())), new JLabel("All saved classes")));
        stats.add(statCard("UNIQUE SUBJECTS", new JLabel(String.valueOf(subjects.size())), new JLabel("Distinct subject codes")));
        stats.add(statCard("SCHEDULED DAYS", new JLabel(String.valueOf(scheduledDays)), new JLabel("Days with classes")));

        FlatButton export = exportButton();
        export.addActionListener(e -> exportCsv(sortedClasses(classes)));
        JPanel exportRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
        exportRow.setOpaque(false);
        exportRow.add(export);

        JPanel top = new JPanel();
        top.setOpaque(false);
        top.setLayout(new BoxLayout(top, BoxLayout.Y_AXIS));
        stats.setAlignmentX(Component.LEFT_ALIGNMENT);
        exportRow.setAlignmentX(Component.LEFT_ALIGNMENT);
        top.add(stats);
        top.add(Box.createVerticalStrut(14));
        top.add(exportRow);
        top.add(Box.createVerticalStrut(14));

        JPanel chartCard = card();
        chartCard.setLayout(new BorderLayout(0, 8));
        JLabel title = new JLabel("Classes by Day");
        title.setFont(f(Font.BOLD, 17));
        title.setForeground(NAVY);
        chartCard.add(title, BorderLayout.NORTH);
        String[] labels = new String[7];
        for (int i = 0; i < 7; i++) {
            labels[i] = DAYS.get(i).substring(0, 3);
        }
        chartCard.add(new BarChart(labels, perDay), BorderLayout.CENTER);

        JPanel body = new JPanel(new BorderLayout());
        body.setOpaque(false);
        body.add(top, BorderLayout.NORTH);
        body.add(chartCard, BorderLayout.CENTER);
        reportsPage.add(body, BorderLayout.CENTER);
        reportsPage.revalidate();
        reportsPage.repaint();
    }

    // ==================================================================
    // SETTINGS + ABOUT
    // ==================================================================

    private JPanel buildSettingsPage() {
        settingsPage = pagePanel();
        return settingsPage;
    }

    private void refreshSettings() {
        if (settingsPage == null) {
            return;
        }
        settingsPage.removeAll();
        settingsPage.add(pageHeader("Account Settings", "Manage your profile and password.", null), BorderLayout.NORTH);

        JPanel box = card();
        box.setLayout(new BoxLayout(box, BoxLayout.Y_AXIS));

        HintField name = new HintField("Your full name");
        name.setText(currentUser.name);
        HintField email = new HintField("");
        email.setText(currentUser.email);
        email.setEditable(false);
        email.setForeground(MUTED);
        HintPassword newPw = new HintPassword("(leave blank to keep current)");
        styleField(name);
        styleField(email);
        styleField(newPw);

        JLabel msg = new JLabel(" ");
        msg.setFont(f(Font.PLAIN, 12));
        msg.setForeground(DANGER);
        msg.setAlignmentX(Component.LEFT_ALIGNMENT);

        FlatButton save = new FlatButton("Update Profile");
        save.setColors(BLUE, BLUE_DARK);
        save.setForeground(Color.WHITE);
        save.setFont(f(Font.BOLD, 14));
        save.setPreferredSize(new Dimension(200, 44));
        save.setMaximumSize(new Dimension(Integer.MAX_VALUE, 44));
        save.setAlignmentX(Component.LEFT_ALIGNMENT);
        save.addActionListener(e -> {
            String newName = name.getText().trim().replaceAll("\\s+", " ");
            String pass = new String(newPw.getPassword());
            if (newName.isEmpty()) {
                msg.setText("Name cannot be empty.");
                return;
            }
            if (newName.length() > 60) {
                msg.setText("Name must be 60 characters or fewer.");
                return;
            }
            if (!pass.isEmpty() && pass.length() < 6) {
                msg.setText("New password must contain at least 6 characters.");
                return;
            }
            String newHash = pass.isEmpty() ? null : hash(pass);
            if (!updateUser(currentUser.email, newName, newHash)) {
                msg.setText("Could not save your changes.");
                return;
            }
            currentUser.name = newName;
            if (newHash != null) {
                currentUser.passwordHash = newHash;
            }
            showDashboard();
            navigate("Settings");
            info("Your profile has been updated.");
        });

        box.add(labeled("Full Name", false, name));
        box.add(Box.createVerticalStrut(12));
        box.add(labeled("Email Address", false, email));
        box.add(Box.createVerticalStrut(12));
        box.add(labeled("New Password", false, newPw));
        box.add(Box.createVerticalStrut(6));
        box.add(msg);
        box.add(Box.createVerticalStrut(8));
        box.add(save);
        box.add(Box.createVerticalStrut(22));
        JSeparator sep = new JSeparator();
        sep.setForeground(LINE);
        sep.setAlignmentX(Component.LEFT_ALIGNMENT);
        sep.setMaximumSize(new Dimension(Integer.MAX_VALUE, 2));
        box.add(sep);
        box.add(Box.createVerticalStrut(18));
        box.add(aboutContent());

        JPanel wrap = new JPanel(new BorderLayout());
        wrap.setOpaque(false);
        JPanel limited = new JPanel(new BorderLayout());
        limited.setOpaque(false);
        limited.setMaximumSize(new Dimension(560, Integer.MAX_VALUE));
        limited.add(box, BorderLayout.NORTH);
        wrap.add(limited, BorderLayout.WEST);
        limited.setPreferredSize(new Dimension(520, 10));
        settingsPage.add(wrap, BorderLayout.CENTER);
        settingsPage.revalidate();
        settingsPage.repaint();
    }

    private JPanel buildAboutPage() {
        JPanel page = pagePanel();
        page.add(pageHeader("About Student Scheduler", "A personal timetable manager for students.", null),
                BorderLayout.NORTH);
        JPanel box = card();
        box.setLayout(new BoxLayout(box, BoxLayout.Y_AXIS));
        box.add(aboutContent());
        JPanel wrap = new JPanel(new BorderLayout());
        wrap.setOpaque(false);
        JPanel limited = new JPanel(new BorderLayout());
        limited.setOpaque(false);
        limited.setPreferredSize(new Dimension(520, 10));
        limited.add(box, BorderLayout.NORTH);
        wrap.add(limited, BorderLayout.WEST);
        page.add(wrap, BorderLayout.CENTER);
        return page;
    }

    private JComponent aboutContent() {
        JPanel p = new JPanel();
        p.setOpaque(false);
        p.setLayout(new BoxLayout(p, BoxLayout.Y_AXIS));
        p.setAlignmentX(Component.LEFT_ALIGNMENT);
        JLabel t = new JLabel("About Student Scheduler");
        t.setFont(f(Font.BOLD, 16));
        t.setForeground(NAVY);
        JLabel v = new JLabel("<html>Version 1.0<br>Plan. Organize. Succeed.<br><br>"
                + "A simple and powerful tool to help students manage their class schedules.<br><br>"
                + "\u2022 Add, edit, search and delete classes<br>"
                + "\u2022 Weekly time-grid calendar with overlap detection<br>"
                + "\u2022 Reports and CSV export<br>"
                + "\u2022 Data saved locally for each account<br><br>"
                + "<span style='color:#64748b'>Stored in: " + escapeHtml(DATA_DIR.getAbsolutePath()) + "</span></html>");
        v.setFont(f(Font.PLAIN, 13));
        v.setForeground(TEXT);
        t.setAlignmentX(Component.LEFT_ALIGNMENT);
        v.setAlignmentX(Component.LEFT_ALIGNMENT);
        p.add(t);
        p.add(Box.createVerticalStrut(8));
        p.add(v);
        return p;
    }

    // ==================================================================
    // ADD / EDIT CLASS DIALOG
    // ==================================================================

    private void openClassDialog(ClassItem existing) {
        JDialog dialog = new JDialog(this, existing == null ? "Add Class" : "Edit Class", true);

        JPanel form = new JPanel();
        form.setBackground(Color.WHITE);
        form.setLayout(new BoxLayout(form, BoxLayout.Y_AXIS));
        form.setBorder(new EmptyBorder(22, 30, 22, 30));

        JLabel title = new JLabel(existing == null ? "Add Class" : "Edit Class");
        title.setFont(f(Font.BOLD, 21));
        title.setForeground(NAVY);
        title.setAlignmentX(Component.LEFT_ALIGNMENT);

        HintField code = new HintField("e.g. CS101");
        HintField name = new HintField("e.g. Intro to Computer Science");
        HintField room = new HintField("e.g. 204");
        HintField instructor = new HintField("e.g. Prof. Reyes");
        styleField(code);
        styleField(name);
        styleField(room);
        styleField(instructor);

        JComboBox<String> day = new JComboBox<>(DAYS.toArray(new String[0]));
        JComboBox<String> type = new JComboBox<>(new String[]{"Lecture", "Laboratory", "Activity", "Online", "Other"});
        styleCombo(day);
        styleCombo(type);

        TimeBox start = new TimeBox(existing == null ? "8:00 AM" : existing.start);
        TimeBox end = new TimeBox(existing == null ? "9:00 AM" : existing.end);

        if (existing != null) {
            code.setText(existing.code);
            name.setText(existing.name);
            room.setText(existing.room);
            instructor.setText(existing.instructor);
            day.setSelectedItem(existing.day);
            type.setSelectedItem(existing.type);
        }

        JLabel hint = new JLabel(" ");
        hint.setFont(f(Font.PLAIN, 12));
        hint.setVerticalAlignment(SwingConstants.TOP);
        hint.setAlignmentX(Component.LEFT_ALIGNMENT);
        hint.setPreferredSize(new Dimension(340, 34));
        hint.setMaximumSize(new Dimension(Integer.MAX_VALUE, 34));

        Runnable refreshHint = () -> {
            String s = start.field.getText().trim();
            String e = end.field.getText().trim();
            if (s.isEmpty() && e.isEmpty()) {
                setHint(hint, "Type a time like 8:00 AM or 13:30, or click the clock.", MUTED);
                return;
            }
            LocalTime sv = null;
            LocalTime ev = null;
            String problem = null;
            if (!s.isEmpty()) {
                try {
                    sv = Times.parse(s);
                } catch (IllegalArgumentException ex) {
                    problem = "Start time: " + ex.getMessage();
                }
            }
            if (!e.isEmpty()) {
                try {
                    ev = Times.parse(e);
                } catch (IllegalArgumentException ex) {
                    if (problem == null) {
                        problem = "End time: " + ex.getMessage();
                    }
                }
            }
            if (problem != null) {
                setHint(hint, problem, DANGER);
            } else if (sv != null && ev != null) {
                if (!sv.isBefore(ev)) {
                    setHint(hint, "End time must be later than start time.", DANGER);
                } else {
                    setHint(hint, "Reads as " + Times.range(sv, ev) + "  \u00b7  " + Times.duration(sv, ev), OK_GREEN);
                }
            } else {
                setHint(hint, "Enter both a start and an end time.", MUTED);
            }
        };
        DocumentListener timeListener = simpleListener(refreshHint);
        start.field.getDocument().addDocumentListener(timeListener);
        end.field.getDocument().addDocumentListener(timeListener);
        refreshHint.run();

        JLabel err = new JLabel(" ");
        err.setFont(f(Font.BOLD, 12));
        err.setForeground(DANGER);
        err.setAlignmentX(Component.LEFT_ALIGNMENT);

        JPanel times = new JPanel(new GridLayout(1, 2, 12, 0));
        times.setOpaque(false);
        times.add(labeled("Start Time", true, start));
        times.add(labeled("End Time", true, end));
        times.setAlignmentX(Component.LEFT_ALIGNMENT);
        times.setMaximumSize(new Dimension(Integer.MAX_VALUE, times.getPreferredSize().height));

        FlatButton save = new FlatButton("Save");
        save.setColors(BLUE, BLUE_DARK);
        save.setForeground(Color.WHITE);
        save.setFont(f(Font.BOLD, 14));
        FlatButton cancel = new FlatButton("Cancel");
        cancel.setColors(Color.WHITE, new Color(240, 245, 252));
        cancel.setOutline(FIELD_LINE);
        cancel.setForeground(TEXT);
        cancel.setFont(f(Font.BOLD, 14));
        JPanel buttons = new JPanel(new GridLayout(1, 2, 12, 0));
        buttons.setOpaque(false);
        buttons.add(cancel);
        buttons.add(save);
        buttons.setAlignmentX(Component.LEFT_ALIGNMENT);
        buttons.setPreferredSize(new Dimension(300, 44));
        buttons.setMaximumSize(new Dimension(Integer.MAX_VALUE, 44));

        form.add(title);
        form.add(Box.createVerticalStrut(14));
        form.add(labeled("Subject Code", true, code));
        form.add(Box.createVerticalStrut(10));
        form.add(labeled("Subject Name", true, name));
        form.add(Box.createVerticalStrut(10));
        form.add(labeled("Day", true, day));
        form.add(Box.createVerticalStrut(10));
        form.add(times);
        form.add(Box.createVerticalStrut(4));
        form.add(hint);
        form.add(Box.createVerticalStrut(6));
        form.add(labeled("Room", false, room));
        form.add(Box.createVerticalStrut(10));
        form.add(labeled("Instructor", false, instructor));
        form.add(Box.createVerticalStrut(10));
        form.add(labeled("Type", false, type));
        form.add(Box.createVerticalStrut(10));
        form.add(err);
        form.add(Box.createVerticalStrut(8));
        form.add(buttons);

        Runnable doSave = () -> {
            for (JComponent c : new JComponent[]{code, name, room, instructor, start, end}) {
                markInvalid(c, false);
            }
            err.setText(" ");

            String subjectCode = code.getText().trim().replaceAll("\\s+", " ").toUpperCase(Locale.ROOT);
            String subjectName = name.getText().trim().replaceAll("\\s+", " ");
            String roomText = room.getText().trim();
            String instructorText = instructor.getText().trim().replaceAll("\\s+", " ");

            if (subjectCode.isEmpty()) {
                fail(err, code, "Subject code is required.");
                return;
            }
            if (!SUBJECT_CODE.matcher(subjectCode).matches()) {
                fail(err, code, "Subject code may use letters, numbers, spaces and - _ . (max 20 characters).");
                return;
            }
            if (subjectName.isEmpty()) {
                fail(err, name, "Subject name is required.");
                return;
            }
            if (subjectName.length() > 60) {
                fail(err, name, "Subject name must be 60 characters or fewer.");
                return;
            }

            LocalTime s;
            LocalTime e;
            try {
                s = start.value();
            } catch (IllegalArgumentException ex) {
                fail(err, start, "Start time: " + ex.getMessage());
                return;
            }
            try {
                e = end.value();
            } catch (IllegalArgumentException ex) {
                fail(err, end, "End time: " + ex.getMessage());
                return;
            }
            if (!s.isBefore(e)) {
                fail(err, end, "End time must be later than start time.");
                return;
            }
            if (roomText.length() > 20) {
                fail(err, room, "Room must be 20 characters or fewer.");
                return;
            }
            if (instructorText.length() > 40) {
                fail(err, instructor, "Instructor must be 40 characters or fewer.");
                return;
            }

            ClassItem candidate = new ClassItem(
                    existing == null ? UUID.randomUUID() : existing.id,
                    subjectCode, subjectName, (String) day.getSelectedItem(),
                    Times.format(s), Times.format(e), roomText, instructorText,
                    (String) type.getSelectedItem());

            ClassItem conflict = findConflict(candidate);
            if (conflict != null) {
                int answer = JOptionPane.showConfirmDialog(dialog,
                        "Schedule conflict detected!\n\n"
                                + "Existing class: " + conflict.code + " - " + conflict.name + "\n"
                                + conflict.day + " " + Times.range(conflict.startT, conflict.endT)
                                + "\n\nNew class: " + candidate.code + " - " + candidate.name + "\n"
                                + candidate.day + " " + Times.range(candidate.startT, candidate.endT)
                                + "\n\nSave anyway?",
                        "Schedule Conflict", JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE);
                if (answer != JOptionPane.YES_OPTION) {
                    return;
                }
            }

            if (existing == null) {
                classes.add(candidate);
            } else {
                for (int i = 0; i < classes.size(); i++) {
                    if (classes.get(i).id.equals(existing.id)) {
                        classes.set(i, candidate);
                        break;
                    }
                }
            }
            saveClasses();
            dialog.dispose();
            refreshAllPages();
        };

        save.addActionListener(ev -> doSave.run());
        cancel.addActionListener(ev -> dialog.dispose());

        JScrollPane scroll = new JScrollPane(form);
        scroll.setBorder(null);
        scroll.getVerticalScrollBar().setUnitIncrement(16);
        dialog.setContentPane(scroll);
        dialog.getRootPane().setDefaultButton(save);
        dialog.pack();
        Dimension d = dialog.getSize();
        Rectangle screen = GraphicsEnvironment.getLocalGraphicsEnvironment().getMaximumWindowBounds();
        dialog.setSize(Math.max(d.width + 20, 460), Math.min(d.height + 4, screen.height - 40));
        dialog.setLocationRelativeTo(this);
        dialog.setVisible(true);
    }

    private void fail(JLabel err, JComponent field, String message) {
        err.setText("<html><body style='width:340px'>" + escapeHtml(message) + "</body></html>");
        markInvalid(field, true);
        field.requestFocusInWindow();
    }

    private void markInvalid(JComponent c, boolean bad) {
        if (c instanceof TimeBox) {
            ((TimeBox) c).setInvalid(bad);
        } else {
            c.setBorder(fieldBorder(bad ? DANGER : FIELD_LINE));
        }
    }

    private static void setHint(JLabel label, String text, Color color) {
        label.setText("<html><body style='width:340px'>" + escapeHtml(text) + "</body></html>");
        label.setForeground(color);
    }

    private ClassItem findConflict(ClassItem candidate) {
        for (ClassItem other : classes) {
            if (other.id.equals(candidate.id)) {
                continue; // editing: ignore the class's old version
            }
            if (candidate.overlaps(other)) {
                return other;
            }
        }
        return null;
    }

    // ==================================================================
    // CSV EXPORT
    // ==================================================================

    private void exportCsv(List<ClassItem> rows) {
        if (rows.isEmpty()) {
            info("There are no classes to export.");
            return;
        }
        JFileChooser chooser = new JFileChooser();
        chooser.setSelectedFile(new File("my-classes.csv"));
        if (chooser.showSaveDialog(this) != JFileChooser.APPROVE_OPTION) {
            return;
        }
        File file = chooser.getSelectedFile();
        if (!file.getName().toLowerCase(Locale.ROOT).endsWith(".csv")) {
            file = new File(file.getParentFile(), file.getName() + ".csv");
        }
        if (file.exists() && JOptionPane.showConfirmDialog(this,
                file.getName() + " already exists. Replace it?", "Export CSV",
                JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE) != JOptionPane.YES_OPTION) {
            return;
        }
        try (PrintWriter writer = new PrintWriter(
                new OutputStreamWriter(new FileOutputStream(file), StandardCharsets.UTF_8))) {
            writer.print('\uFEFF'); // lets Excel detect UTF-8
            writer.println("Subject Code,Subject Name,Day,Start Time,End Time,Room,Instructor,Type");
            for (ClassItem c : rows) {
                writer.println(csv(c.code) + "," + csv(c.name) + "," + csv(c.day) + "," + csv(c.start) + ","
                        + csv(c.end) + "," + csv(c.room) + "," + csv(c.instructor) + "," + csv(c.type));
            }
            info("Exported " + rows.size() + (rows.size() == 1 ? " class" : " classes") + " to " + file.getName() + ".");
        } catch (IOException ex) {
            error("Export failed: " + ex.getMessage());
        }
    }

    private static String csv(String value) {
        String v = value == null ? "" : value;
        if (!v.isEmpty() && "=+-@".indexOf(v.charAt(0)) >= 0) {
            v = "'" + v; // stop spreadsheet formula injection
        }
        return "\"" + v.replace("\"", "\"\"") + "\"";
    }

    // ==================================================================
    // UI HELPERS
    // ==================================================================

    private static Font f(int style, int size) {
        return new Font("SansSerif", style, size);
    }

    private static LocalDate mondayOf(LocalDate d) {
        return d.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
    }

    private static String initials(String name) {
        StringBuilder sb = new StringBuilder();
        for (String part : name.trim().split("\\s+")) {
            if (!part.isEmpty() && sb.length() < 2) {
                sb.append(Character.toUpperCase(part.charAt(0)));
            }
        }
        return sb.length() == 0 ? "?" : sb.toString();
    }

    private static String escapeHtml(String v) {
        return v.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }

    private static Border fieldBorder(Color line) {
        return new CompoundBorder(new LineBorder(line, 1, true), new EmptyBorder(7, 10, 7, 10));
    }

    private static DocumentListener simpleListener(Runnable r) {
        return new DocumentListener() {
            @Override
            public void insertUpdate(DocumentEvent e) {
                r.run();
            }

            @Override
            public void removeUpdate(DocumentEvent e) {
                r.run();
            }

            @Override
            public void changedUpdate(DocumentEvent e) {
                r.run();
            }
        };
    }

    private static void styleField(JTextComponent field) {
        field.setBorder(fieldBorder(FIELD_LINE));
        field.setFont(f(Font.PLAIN, 14));
        field.setForeground(TEXT);
        field.setBackground(Color.WHITE);
        field.setCaretColor(BLUE);
        field.setPreferredSize(new Dimension(220, 40));
        field.setMaximumSize(new Dimension(Integer.MAX_VALUE, 40));
        field.setAlignmentX(Component.LEFT_ALIGNMENT);
        field.addFocusListener(new FocusAdapter() {
            @Override
            public void focusGained(FocusEvent e) {
                field.setBorder(fieldBorder(BLUE));
            }

            @Override
            public void focusLost(FocusEvent e) {
                field.setBorder(fieldBorder(FIELD_LINE));
            }
        });
    }

    private static void styleCombo(JComboBox<?> combo) {
        combo.setFont(f(Font.PLAIN, 14));
        combo.setBackground(Color.WHITE);
        combo.setPreferredSize(new Dimension(220, 40));
        combo.setMaximumSize(new Dimension(Integer.MAX_VALUE, 40));
        combo.setAlignmentX(Component.LEFT_ALIGNMENT);
    }

    /** A caption (with optional red asterisk) stacked above an input. */
    private static JPanel labeled(String text, boolean required, JComponent input) {
        JPanel p = new JPanel();
        p.setOpaque(false);
        p.setLayout(new BoxLayout(p, BoxLayout.Y_AXIS));
        JLabel l = new JLabel("<html>" + escapeHtml(text)
                + (required ? " <font color='#dc3545'>*</font>" : "") + "</html>");
        l.setFont(f(Font.BOLD, 12));
        l.setForeground(TEXT);
        l.setAlignmentX(Component.LEFT_ALIGNMENT);
        input.setAlignmentX(Component.LEFT_ALIGNMENT);
        p.add(l);
        p.add(Box.createVerticalStrut(5));
        p.add(input);
        p.setAlignmentX(Component.LEFT_ALIGNMENT);
        p.setMaximumSize(new Dimension(Integer.MAX_VALUE, p.getPreferredSize().height));
        return p;
    }

    private static JLabel smallLabel(String text) {
        JLabel l = new JLabel(text);
        l.setFont(f(Font.BOLD, 12));
        l.setForeground(TEXT);
        return l;
    }

    private static JButton linkButton(String text) {
        JButton b = new JButton(text);
        b.setContentAreaFilled(false);
        b.setBorderPainted(false);
        b.setFocusPainted(false);
        b.setOpaque(false);
        b.setMargin(new Insets(0, 0, 0, 0));
        b.setBorder(new EmptyBorder(2, 2, 2, 2));
        b.setForeground(BLUE);
        b.setFont(f(Font.BOLD, 13));
        b.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        return b;
    }

    private static FlatButton exportButton() {
        FlatButton b = new FlatButton("Export CSV");
        b.setColors(BLUE, BLUE_DARK);
        b.setForeground(Color.WHITE);
        b.setFont(f(Font.BOLD, 13));
        b.setPreferredSize(new Dimension(130, 40));
        return b;
    }

    private static JPanel pagePanel() {
        JPanel p = new JPanel(new BorderLayout(0, 14));
        p.setBackground(BG);
        p.setBorder(new EmptyBorder(24, 28, 24, 28));
        return p;
    }

    private static JPanel pageHeader(String title, String subtitle, JComponent action) {
        JPanel p = new JPanel(new BorderLayout());
        p.setOpaque(false);
        p.setBorder(new EmptyBorder(0, 0, 4, 0));
        JPanel text = new JPanel();
        text.setOpaque(false);
        text.setLayout(new BoxLayout(text, BoxLayout.Y_AXIS));
        JLabel h = new JLabel(title);
        h.setFont(f(Font.BOLD, 24));
        h.setForeground(NAVY);
        JLabel s = new JLabel(subtitle);
        s.setFont(f(Font.PLAIN, 14));
        s.setForeground(MUTED);
        text.add(h);
        text.add(Box.createVerticalStrut(4));
        text.add(s);
        p.add(text, BorderLayout.WEST);
        if (action != null) {
            p.add(action, BorderLayout.EAST);
        }
        return p;
    }

    private static JPanel card() {
        JPanel p = new JPanel();
        p.setBackground(Color.WHITE);
        p.setBorder(new CompoundBorder(new LineBorder(LINE, 1, true), new EmptyBorder(18, 20, 18, 20)));
        return p;
    }

    private static JPanel statCard(String title, JLabel value, JLabel note) {
        JPanel p = card();
        p.setLayout(new BoxLayout(p, BoxLayout.Y_AXIS));
        JLabel h = new JLabel(title);
        h.setFont(f(Font.BOLD, 11));
        h.setForeground(MUTED);
        value.setFont(f(Font.BOLD, 24));
        value.setForeground(NAVY);
        note.setFont(f(Font.PLAIN, 12));
        note.setForeground(MUTED);
        h.setAlignmentX(Component.LEFT_ALIGNMENT);
        value.setAlignmentX(Component.LEFT_ALIGNMENT);
        note.setAlignmentX(Component.LEFT_ALIGNMENT);
        p.add(h);
        p.add(Box.createVerticalStrut(6));
        p.add(value);
        p.add(Box.createVerticalStrut(4));
        p.add(note);
        return p;
    }

    private static void styleTable(JTable table) {
        table.setRowHeight(36);
        table.setFont(f(Font.PLAIN, 13));
        table.setForeground(TEXT);
        table.setBackground(Color.WHITE);
        table.setGridColor(new Color(236, 241, 248));
        table.setShowVerticalLines(false);
        table.setIntercellSpacing(new Dimension(0, 1));
        table.setSelectionBackground(new Color(219, 234, 254));
        table.setSelectionForeground(TEXT);
        table.setFillsViewportHeight(true);
        table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        table.setAutoCreateRowSorter(true);

        table.setDefaultRenderer(Object.class, new DefaultTableCellRenderer() {
            @Override
            public Component getTableCellRendererComponent(JTable t, Object v, boolean sel, boolean foc,
                                                           int r, int c) {
                JLabel l = (JLabel) super.getTableCellRendererComponent(t, v, sel, false, r, c);
                l.setBorder(new EmptyBorder(0, 12, 0, 8));
                return l;
            }
        });

        JTableHeader header = table.getTableHeader();
        header.setReorderingAllowed(false);
        header.setPreferredSize(new Dimension(0, 38));
        header.setDefaultRenderer(new DefaultTableCellRenderer() {
            @Override
            public Component getTableCellRendererComponent(JTable t, Object v, boolean sel, boolean foc,
                                                           int r, int c) {
                JLabel l = (JLabel) super.getTableCellRendererComponent(t, v, false, false, r, c);
                l.setOpaque(true);
                l.setBackground(new Color(246, 249, 253));
                l.setForeground(NAVY);
                l.setFont(f(Font.BOLD, 12));
                l.setBorder(new CompoundBorder(new MatteBorder(0, 0, 1, 0, LINE), new EmptyBorder(0, 12, 0, 8)));
                return l;
            }
        });

        int[] widths = {100, 220, 60, 90, 90, 70, 150, 90};
        for (int i = 0; i < widths.length && i < table.getColumnCount(); i++) {
            table.getColumnModel().getColumn(i).setPreferredWidth(widths[i]);
        }
    }

    private static JScrollPane tableScroll(JTable table) {
        JScrollPane sp = new JScrollPane(table);
        sp.setColumnHeaderView(table.getTableHeader());
        sp.setBorder(null);
        sp.getViewport().setBackground(Color.WHITE);
        return sp;
    }

    private void error(String message) {
        JOptionPane.showMessageDialog(this, message, "Student Scheduler", JOptionPane.ERROR_MESSAGE);
    }

    private void info(String message) {
        JOptionPane.showMessageDialog(this, message, "Student Scheduler", JOptionPane.INFORMATION_MESSAGE);
    }

    private static String hash(String password) {
        try {
            byte[] bytes = MessageDigest.getInstance("SHA-256").digest(password.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder();
            for (byte b : bytes) {
                sb.append(String.format("%02x", b));
            }
            return sb.toString();
        } catch (Exception ex) {
            throw new RuntimeException(ex);
        }
    }

    private static String encode(String value) {
        return Base64.getEncoder().encodeToString(value.getBytes(StandardCharsets.UTF_8));
    }

    private static String decode(String value) {
        return new String(Base64.getDecoder().decode(value), StandardCharsets.UTF_8);
    }

    private static void appendLine(File file, String line) {
        try (PrintWriter writer = new PrintWriter(new FileWriter(file, true))) {
            writer.println(line);
        } catch (IOException ex) {
            throw new RuntimeException(ex);
        }
    }

    // ==================================================================
    // DATA CLASSES
    // ==================================================================

    private static class User {
        String name;
        final String email;
        String passwordHash;

        User(String name, String email, String passwordHash) {
            this.name = name;
            this.email = email;
            this.passwordHash = passwordHash;
        }
    }

    private static class AuthForm {
        JPanel panel;
        JButton submit;
        JButton switchLink;
        JComponent focus;
    }

    private static class ClassItem {
        final UUID id;
        final String code, name, day, room, instructor, type;
        final LocalTime startT, endT;
        final String start, end; // always normalised, e.g. "9:15 AM"

        /** Throws IllegalArgumentException if a time or the day is invalid. */
        ClassItem(UUID id, String code, String name, String day, String startRaw, String endRaw,
                  String room, String instructor, String type) {
            if (!DAYS.contains(day)) {
                throw new IllegalArgumentException("Unknown day: " + day);
            }
            this.id = id;
            this.code = code;
            this.name = name;
            this.day = day;
            this.startT = Times.parse(startRaw);
            this.endT = Times.parse(endRaw);
            if (!startT.isBefore(endT)) {
                throw new IllegalArgumentException("End must be after start.");
            }
            this.start = Times.format(startT);
            this.end = Times.format(endT);
            this.room = room;
            this.instructor = instructor;
            this.type = type;
        }

        boolean overlaps(ClassItem o) {
            return day.equals(o.day) && startT.isBefore(o.endT) && o.startT.isBefore(endT);
        }

        /** "Room 204" for numbered rooms, otherwise the name as typed (e.g. "Gym"). */
        String roomLabel() {
            if (room == null || room.isBlank()) {
                return "";
            }
            return Character.isDigit(room.charAt(0)) ? "Room " + room : room;
        }

        Object[] toRow() {
            return new Object[]{code, name, day.substring(0, 3), start, end, room, instructor, type};
        }
    }

    // ==================================================================
    // TIME PARSING / FORMATTING  (locale independent on purpose)
    // ==================================================================

    private static final class Times {
        private static final Pattern P =
                Pattern.compile("^(\\d{1,2})(?:[:.]?(\\d{2}))?\\s*(?:([AP])\\.?\\s*M?\\.?)?$");

        /**
         * Accepts 8:00 AM, 8:00am, 8 AM, 830pm, 1:30 P.M., 13:30, 0:15.
         * A bare 1-12 with no AM/PM is rejected as ambiguous instead of guessed.
         */
        static LocalTime parse(String raw) {
            if (raw == null || raw.trim().isEmpty()) {
                throw new IllegalArgumentException("Enter a time.");
            }
            String text = raw.trim()
                    .replace('\u00a0', ' ').replace('\u202f', ' ').replace('\u2009', ' ')
                    .toUpperCase(Locale.ROOT);
            Matcher m = P.matcher(text);
            if (!m.matches()) {
                throw new IllegalArgumentException("Couldn't read \"" + raw.trim()
                        + "\" as a time. Try 8:00 AM, 1:30 PM or 13:30.");
            }
            int h = Integer.parseInt(m.group(1));
            int min = m.group(2) == null ? 0 : Integer.parseInt(m.group(2));
            String ap = m.group(3);
            if (min > 59) {
                throw new IllegalArgumentException("Minutes must be between 00 and 59.");
            }
            if (ap != null) {
                if (h < 1 || h > 12) {
                    throw new IllegalArgumentException("With AM/PM the hour must be 1 to 12 (for example 1:30 PM).");
                }
                h = ap.equals("A") ? (h == 12 ? 0 : h) : (h == 12 ? 12 : h + 12);
            } else {
                if (h > 23) {
                    throw new IllegalArgumentException("The hour must be between 0 and 23.");
                }
                if (h >= 1 && h <= 12) {
                    String t = h + ":" + String.format("%02d", min);
                    throw new IllegalArgumentException("Add AM or PM (for example " + t + " AM or " + t
                            + " PM), or use 24-hour time like 13:30.");
                }
            }
            return LocalTime.of(h, min);
        }

        static String format(LocalTime t) {
            int h12 = t.getHour() % 12 == 0 ? 12 : t.getHour() % 12;
            return String.format(Locale.US, "%d:%02d %s", h12, t.getMinute(), t.getHour() < 12 ? "AM" : "PM");
        }

        /** "8:00 - 9:15 AM" when both share AM/PM, else "11:00 AM - 1:15 PM". */
        static String range(LocalTime s, LocalTime e) {
            String a = format(s);
            String b = format(e);
            if (a.endsWith("AM") == b.endsWith("AM")) {
                return a.substring(0, a.length() - 3) + " \u2013 " + b;
            }
            return a + " \u2013 " + b;
        }

        static String duration(LocalTime s, LocalTime e) {
            long mins = Duration.between(s, e).toMinutes();
            long h = mins / 60;
            long m = mins % 60;
            if (h == 0) {
                return m + " min";
            }
            return m == 0 ? h + " h" : h + " h " + m + " min";
        }
    }

    // ==================================================================
    // CUSTOM WIDGETS
    // ==================================================================

    // ------------------------------------------------------------------
    // Login screen components (SchedGuard prototype look)
    // ------------------------------------------------------------------

    /** Soft mint page background with two light radial glows. */
    private static class GreenBackdrop extends JPanel {
        GreenBackdrop() {
            setBackground(new Color(0xe4, 0xf2, 0xe9));
        }

        @Override
        protected void paintComponent(Graphics g) {
            super.paintComponent(g);
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            int w = getWidth();
            int h = getHeight();
            glow(g2, w * 0.12f, h * 0.18f, Math.max(w, h) * 0.45f, new Color(74, 222, 128, 64));
            glow(g2, w * 0.88f, h * 0.84f, Math.max(w, h) * 0.50f, new Color(22, 163, 74, 41));
            g2.dispose();
        }

        private static void glow(Graphics2D g2, float cx, float cy, float r, Color c) {
            g2.setPaint(new RadialGradientPaint(cx, cy, r, new float[]{0f, 1f},
                    new Color[]{c, new Color(c.getRed(), c.getGreen(), c.getBlue(), 0)}));
            g2.fill(new Rectangle2D.Float(cx - r, cy - r, r * 2, r * 2));
        }
    }

    /** Rounded mint window with a soft shadow and the three green slopes along the bottom. */
    private static class WindowCard extends JPanel {
        static final int SHADOW = 22;
        private static final int ARC = 36;

        WindowCard() {
            setOpaque(false);
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            int x = SHADOW;
            int y = SHADOW;
            int w = getWidth() - SHADOW * 2;
            int h = getHeight() - SHADOW * 2;

            int spread = SHADOW - 6;
            for (int i = spread; i > 0; i--) {
                int alpha = Math.max(1, (int) (16 * (1.0 - i / (double) spread)));
                g2.setColor(new Color(17, 94, 59, alpha));
                g2.fill(new RoundRectangle2D.Double(x - i, y - i + 5, w + i * 2, h + i * 2, ARC + i, ARC + i));
            }

            RoundRectangle2D shape = new RoundRectangle2D.Double(x, y, w, h, ARC, ARC);
            g2.setColor(G_MINT_50);
            g2.fill(shape);

            Shape oldClip = g2.getClip();
            java.awt.geom.AffineTransform oldTx = g2.getTransform();
            g2.clip(shape);
            double sx = w / 1000.0;
            double sy = Math.min(140, h * 0.28) / 280.0;
            g2.translate(x, y + h - 280 * sy);
            g2.scale(sx, sy);

            Path2D wave1 = new Path2D.Double();
            wave1.moveTo(0, 165);
            wave1.curveTo(280, 190, 610, 120, 1000, 32);
            wave1.lineTo(1000, 280);
            wave1.lineTo(0, 280);
            wave1.closePath();
            g2.setPaint(new GradientPaint(0, 0, new Color(134, 239, 172, 87), 1000, 280, new Color(74, 222, 128, 133)));
            g2.fill(wave1);

            Path2D wave2 = new Path2D.Double();
            wave2.moveTo(0, 205);
            wave2.curveTo(320, 225, 650, 155, 1000, 76);
            wave2.lineTo(1000, 280);
            wave2.lineTo(0, 280);
            wave2.closePath();
            g2.setPaint(new GradientPaint(0, 56, new Color(74, 222, 128, 158), 1000, 238, new Color(22, 163, 74, 199)));
            g2.fill(wave2);

            Path2D wave3 = new Path2D.Double();
            wave3.moveTo(240, 280);
            wave3.curveTo(520, 250, 770, 185, 1000, 124);
            wave3.lineTo(1000, 280);
            wave3.closePath();
            g2.setPaint(new GradientPaint(150, 0, new Color(21, 128, 61, 235), 950, 280, new Color(20, 83, 45, 250)));
            g2.fill(wave3);

            g2.setTransform(oldTx);
            g2.setClip(oldClip);
            g2.setColor(Color.WHITE);
            g2.draw(shape);
            g2.dispose();
            super.paintComponent(g);
        }
    }

    /** Calendar-with-graduation-cap logo, ported from the prototype's SVG. */
    private static class Emblem extends JComponent {
        Emblem() {
            setPreferredSize(new Dimension(100, 84));
            setMinimumSize(new Dimension(100, 84));
            setMaximumSize(new Dimension(100, 84));
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
            double s = Math.min(getWidth() / 120.0, getHeight() / 100.0);
            g2.translate((getWidth() - 120 * s) / 2, (getHeight() - 100 * s) / 2);
            g2.scale(s, s);

            g2.setPaint(new GradientPaint(0, 18, G_EMERALD_600, 0, 84, G_FOREST_900));
            g2.fill(new RoundRectangle2D.Double(14, 18, 66, 66, 26, 26));
            g2.setColor(Color.WHITE);
            g2.fill(new RoundRectangle2D.Double(20, 33, 54, 45, 16, 16));

            g2.setColor(G_MINT_400);
            for (int rx : new int[]{27, 44, 61}) {
                g2.fill(new RoundRectangle2D.Double(rx, 11, 6, 14, 6, 6));
            }

            g2.setColor(G_EMERALD_600);
            g2.fill(new RoundRectangle2D.Double(26, 39, 12, 11, 5, 5));
            g2.setColor(G_MINT_300);
            g2.fill(new RoundRectangle2D.Double(41, 39, 12, 11, 5, 5));
            g2.setColor(G_MINT_100);
            g2.fill(new RoundRectangle2D.Double(56, 39, 12, 11, 5, 5));
            g2.setColor(G_MINT_300);
            g2.fill(new RoundRectangle2D.Double(26, 53, 12, 11, 5, 5));
            g2.setColor(G_EMERALD_500);
            g2.fill(new RoundRectangle2D.Double(41, 53, 12, 11, 5, 5));

            g2.setStroke(new BasicStroke(1.8f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            g2.setColor(Color.WHITE);
            g2.draw(Icons.poly(29, 44.5, 31, 46.5, 35, 42.5));
            g2.draw(Icons.poly(44, 58.5, 46, 60.5, 50, 56.5));
            g2.setStroke(new BasicStroke(1.6f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            g2.setColor(G_FOREST_900);
            g2.draw(new Line2D.Double(47, 41.5, 47, 47.5));
            g2.draw(new Line2D.Double(44, 44.5, 50, 44.5));
            g2.draw(new Line2D.Double(32, 55.5, 32, 61.5));
            g2.draw(new Line2D.Double(29, 58.5, 35, 58.5));

            Path2D tassel = new Path2D.Double();
            tassel.moveTo(62, 56);
            tassel.lineTo(62, 70);
            tassel.curveTo(62, 76, 74, 80, 86, 80);
            tassel.curveTo(98, 80, 110, 76, 110, 70);
            tassel.lineTo(110, 56);
            tassel.closePath();
            g2.setColor(G_FOREST_900);
            g2.fill(tassel);

            Path2D top = Icons.poly(86, 33, 118, 47, 86, 61, 54, 47);
            top.closePath();
            g2.setPaint(new GradientPaint(86, 33, G_EMERALD_500, 118, 61, G_FOREST_800));
            g2.fill(top);

            g2.setStroke(new BasicStroke(2.5f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            g2.setColor(G_MINT_400);
            g2.draw(Icons.poly(86, 47, 107, 54, 107, 70));
            g2.fill(new Ellipse2D.Double(104, 69, 6, 6));
            g2.dispose();
        }
    }

    /** Pill-shaped input: leading icon, plain text field, optional trailing control. */
    private static class PillField extends JPanel {
        private boolean focused;

        PillField(String icon, JTextComponent input, JComponent trailing) {
            super(new BorderLayout(10, 0));
            setOpaque(false);
            setBorder(new EmptyBorder(0, 18, 0, 16));
            setPreferredSize(new Dimension(300, 46));
            setMaximumSize(new Dimension(Integer.MAX_VALUE, 46));
            setAlignmentX(Component.LEFT_ALIGNMENT);

            add(new JLabel(Icons.of(icon, 17, G_FOREST_800)), BorderLayout.WEST);

            input.setBorder(null);
            input.setOpaque(false);
            input.setFont(f(Font.PLAIN, 14));
            input.setForeground(new Color(0x0f, 0x29, 0x1e));
            input.setCaretColor(G_EMERALD_700);
            add(input, BorderLayout.CENTER);
            if (trailing != null) {
                add(trailing, BorderLayout.EAST);
            }
            input.addFocusListener(new FocusAdapter() {
                @Override
                public void focusGained(FocusEvent e) {
                    focused = true;
                    repaint();
                }

                @Override
                public void focusLost(FocusEvent e) {
                    focused = false;
                    repaint();
                }
            });
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            int w = getWidth();
            int h = getHeight();
            if (focused) {
                g2.setColor(new Color(22, 163, 74, 41));
                g2.setStroke(new BasicStroke(5f));
                g2.draw(new RoundRectangle2D.Double(2.5, 2.5, w - 5, h - 5, h - 5, h - 5));
            }
            g2.setColor(new Color(255, 255, 255, 245));
            g2.fill(new RoundRectangle2D.Double(3, 3, w - 6, h - 6, h - 6, h - 6));
            g2.setColor(focused ? G_EMERALD_600 : G_PILL_LINE);
            g2.setStroke(new BasicStroke(1f));
            g2.draw(new RoundRectangle2D.Double(3, 3, w - 7, h - 7, h - 6, h - 6));
            g2.dispose();
        }
    }

    /** Full-width green gradient pill button (the prototype's primary button). */
    private static class GradientPillButton extends JButton {
        private boolean over;

        GradientPillButton(String text) {
            super(text);
            setContentAreaFilled(false);
            setBorderPainted(false);
            setFocusPainted(false);
            setOpaque(false);
            setForeground(Color.WHITE);
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            addMouseListener(new MouseAdapter() {
                @Override
                public void mouseEntered(MouseEvent e) {
                    over = true;
                    repaint();
                }

                @Override
                public void mouseExited(MouseEvent e) {
                    over = false;
                    repaint();
                }
            });
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            int w = getWidth();
            int h = getHeight();
            int bh = h - 4;
            g2.setColor(new Color(22, 163, 74, 50));
            g2.fill(new RoundRectangle2D.Double(3, 5, w - 6, bh, bh, bh));
            Color a = over ? G_EMERALD_500 : G_EMERALD_600;
            Color b = over ? G_EMERALD_600 : G_EMERALD_700;
            g2.setPaint(new GradientPaint(0, 0, a, w, bh, b));
            g2.fill(new RoundRectangle2D.Double(0, 0, w, bh, bh, bh));
            g2.dispose();
            super.paintComponent(g);
        }
    }

    /** Round avatar with initials. */
    private static class AvatarDot extends JComponent {
        private final String text;
        private final Color color;
        private final int size;

        AvatarDot(String text, Color color, int size) {
            this.text = text;
            this.color = color;
            this.size = size;
            Dimension d = new Dimension(size, size);
            setPreferredSize(d);
            setMinimumSize(d);
            setMaximumSize(d);
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            g2.setColor(color);
            g2.fillOval(0, 0, size, size);
            g2.setColor(Color.WHITE);
            g2.setFont(f(Font.BOLD, Math.max(9, size * 13 / 38)));
            FontMetrics fm = g2.getFontMetrics();
            g2.drawString(text, (size - fm.stringWidth(text)) / 2, (size - fm.getHeight()) / 2 + fm.getAscent());
            g2.dispose();
        }
    }

    /** Panel with a rounded fill and outline. */
    private static class RoundedPanel extends JPanel {
        private final Color fill;
        private final Color line;
        private final int arc;

        RoundedPanel(Color fill, Color line, int arc) {
            this.fill = fill;
            this.line = line;
            this.arc = arc;
            setOpaque(false);
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setColor(fill);
            g2.fill(new RoundRectangle2D.Double(0, 0, getWidth() - 1, getHeight() - 1, arc, arc));
            g2.setColor(line);
            g2.draw(new RoundRectangle2D.Double(0, 0, getWidth() - 1, getHeight() - 1, arc, arc));
            g2.dispose();
            super.paintComponent(g);
        }
    }

    /** Small pill under the logo showing who is signing in. */
    private static class UserBadge extends JPanel {
        UserBadge(String name, String email, Color color) {
            super(new FlowLayout(FlowLayout.CENTER, 8, 0));
            setOpaque(false);
            setBorder(new EmptyBorder(5, 6, 5, 8));
            add(new AvatarDot(initialsOf(name), color, 22));
            JLabel l = new JLabel(name + "  \u2022  " + email);
            l.setFont(f(Font.BOLD, 12));
            l.setForeground(G_FOREST_900);
            add(l);
            Dimension d = getPreferredSize();
            setMaximumSize(d);
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            int h = getHeight() - 1;
            g2.setColor(new Color(255, 255, 255, 235));
            g2.fill(new RoundRectangle2D.Double(0, 0, getWidth() - 1, h, h, h));
            g2.setColor(new Color(0xb6, 0xe3, 0xc6));
            g2.draw(new RoundRectangle2D.Double(0, 0, getWidth() - 1, h, h, h));
            g2.dispose();
        }
    }

    /** White pill with a green outline (the prototype's secondary button). */
    private static class OutlinePillButton extends JButton {
        private boolean over;

        OutlinePillButton(String text) {
            super(text);
            setContentAreaFilled(false);
            setBorderPainted(false);
            setFocusPainted(false);
            setOpaque(false);
            setFont(f(Font.BOLD, 13));
            setForeground(G_FOREST_900);
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            addMouseListener(new MouseAdapter() {
                @Override
                public void mouseEntered(MouseEvent e) {
                    over = true;
                    repaint();
                }

                @Override
                public void mouseExited(MouseEvent e) {
                    over = false;
                    repaint();
                }
            });
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            int w = getWidth();
            int h = getHeight();
            g2.setColor(over ? new Color(0xf0, 0xfd, 0xf4) : new Color(255, 255, 255, 240));
            g2.fill(new RoundRectangle2D.Double(1, 1, w - 3, h - 3, h - 3, h - 3));
            g2.setColor(over ? G_EMERALD_600 : new Color(0x8e, 0xc2, 0xa3));
            g2.setStroke(new BasicStroke(1.5f));
            g2.draw(new RoundRectangle2D.Double(1, 1, w - 3, h - 3, h - 3, h - 3));
            g2.dispose();
            super.paintComponent(g);
        }
    }

    /** One saved profile: click anywhere to sign in, the x deletes the account. */
    private static class ProfileCard extends JPanel {
        private boolean over;
        private final JLabel signIn = new JLabel("Sign In \u2192");

        ProfileCard(User u, int classCount, Runnable onOpen, Runnable onDelete) {
            super(new BorderLayout(11, 0));
            setOpaque(false);
            setBorder(new EmptyBorder(10, 12, 10, 10));
            setPreferredSize(new Dimension(300, 60));
            setMinimumSize(new Dimension(0, 60));
            setMaximumSize(new Dimension(Integer.MAX_VALUE, 60));
            setAlignmentX(Component.LEFT_ALIGNMENT);
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));

            JPanel text = new JPanel();
            text.setOpaque(false);
            text.setLayout(new BoxLayout(text, BoxLayout.Y_AXIS));
            JLabel name = new JLabel(u.name);
            name.setFont(f(Font.BOLD, 13));
            name.setForeground(G_FOREST_900);
            JLabel tag = new JLabel(classCount + (classCount == 1 ? " class" : " classes"));
            tag.setFont(f(Font.BOLD, 10));
            tag.setForeground(G_FOREST_800);
            tag.setOpaque(true);
            tag.setBackground(G_MINT_100);
            tag.setBorder(new EmptyBorder(1, 6, 1, 6));
            JPanel nameRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 0));
            nameRow.setOpaque(false);
            nameRow.setAlignmentX(Component.LEFT_ALIGNMENT);
            nameRow.add(name);
            nameRow.add(tag);
            nameRow.setBorder(new EmptyBorder(0, -6, 0, 0));
            JLabel meta = new JLabel(u.email);
            meta.setFont(f(Font.PLAIN, 11));
            meta.setForeground(G_MUTED);
            name.setAlignmentX(Component.LEFT_ALIGNMENT);
            meta.setAlignmentX(Component.LEFT_ALIGNMENT);
            text.add(Box.createVerticalGlue());
            text.add(nameRow);
            text.add(Box.createVerticalStrut(2));
            text.add(meta);
            text.add(Box.createVerticalGlue());

            signIn.setFont(f(Font.BOLD, 11));
            signIn.setOpaque(true);
            signIn.setBorder(new EmptyBorder(4, 9, 4, 9));
            styleSignIn(false);

            JLabel remove = new JLabel("\u00d7", SwingConstants.CENTER);
            remove.setFont(f(Font.BOLD, 18));
            remove.setForeground(new Color(0x84, 0xa0, 0x91));
            remove.setPreferredSize(new Dimension(26, 26));
            remove.setToolTipText("Delete this account");
            remove.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            remove.addMouseListener(new MouseAdapter() {
                @Override
                public void mouseEntered(MouseEvent e) {
                    remove.setForeground(new Color(0xdc, 0x26, 0x26));
                }

                @Override
                public void mouseExited(MouseEvent e) {
                    remove.setForeground(new Color(0x84, 0xa0, 0x91));
                }

                @Override
                public void mouseClicked(MouseEvent e) {
                    e.consume();
                    onDelete.run();
                }
            });

            JPanel actions = new JPanel(new FlowLayout(FlowLayout.RIGHT, 6, 0));
            actions.setOpaque(false);
            JPanel actionsWrap = new JPanel(new GridBagLayout());
            actionsWrap.setOpaque(false);
            actions.add(signIn);
            actions.add(remove);
            actionsWrap.add(actions);

            add(new AvatarDot(initialsOf(u.name), avatarColor(u.email), 38), BorderLayout.WEST);
            add(text, BorderLayout.CENTER);
            add(actionsWrap, BorderLayout.EAST);

            MouseAdapter hover = new MouseAdapter() {
                @Override
                public void mouseEntered(MouseEvent e) {
                    set(true);
                }

                @Override
                public void mouseExited(MouseEvent e) {
                    Point p = SwingUtilities.convertPoint((Component) e.getSource(), e.getPoint(), ProfileCard.this);
                    if (!ProfileCard.this.contains(p)) {
                        set(false);
                    }
                }

                @Override
                public void mouseClicked(MouseEvent e) {
                    if (!e.isConsumed()) {
                        onOpen.run();
                    }
                }
            };
            addMouseListener(hover);
            for (Component c : new Component[]{text, nameRow, name, tag, meta, signIn, actionsWrap, actions}) {
                c.addMouseListener(hover);
                c.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            }
        }

        private void set(boolean value) {
            over = value;
            styleSignIn(value);
            repaint();
        }

        private void styleSignIn(boolean hot) {
            signIn.setBackground(hot ? G_EMERALD_600 : G_MINT_100);
            signIn.setForeground(hot ? Color.WHITE : G_EMERALD_700);
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            int w = getWidth() - 1;
            int h = getHeight() - 1;
            g2.setColor(over ? Color.WHITE : new Color(0xf8, 0xfc, 0xf9));
            g2.fill(new RoundRectangle2D.Double(0, 0, w, h, 14, 14));
            g2.setColor(over ? G_EMERALD_600 : new Color(0xdc, 0xee, 0xe2));
            g2.draw(new RoundRectangle2D.Double(0, 0, w, h, 14, 14));
            g2.dispose();
            super.paintComponent(g);
        }
    }

    /** Button that paints its own rounded background, so colours work in every look-and-feel. */
    private static class FlatButton extends JButton {
        private Color base;
        private Color hover;
        private Color outline;
        private boolean over;

        FlatButton(String text) {
            super(text);
            setContentAreaFilled(false);
            setBorderPainted(false);
            setFocusPainted(false);
            setOpaque(false);
            setBorder(new EmptyBorder(8, 14, 8, 14));
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            addMouseListener(new MouseAdapter() {
                @Override
                public void mouseEntered(MouseEvent e) {
                    over = true;
                    repaint();
                }

                @Override
                public void mouseExited(MouseEvent e) {
                    over = false;
                    repaint();
                }
            });
        }

        void setColors(Color base, Color hover) {
            this.base = base;
            this.hover = hover;
            repaint();
        }

        void setOutline(Color c) {
            this.outline = c;
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            Color c = over && hover != null ? hover : base;
            if (c != null) {
                g2.setColor(c);
                g2.fillRoundRect(0, 0, getWidth(), getHeight(), 12, 12);
            }
            if (outline != null) {
                g2.setColor(outline);
                g2.drawRoundRect(0, 0, getWidth() - 1, getHeight() - 1, 12, 12);
            }
            g2.dispose();
            super.paintComponent(g);
        }
    }

    private static class UnderlineTab extends JButton {
        private boolean selected;

        UnderlineTab(String text) {
            super(text);
            setContentAreaFilled(false);
            setBorderPainted(false);
            setFocusPainted(false);
            setOpaque(false);
            setPreferredSize(new Dimension(200, 46));
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        }

        void setSelectedTab(boolean s) {
            selected = s;
            repaint();
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            g2.setFont(f(selected ? Font.BOLD : Font.PLAIN, 15));
            g2.setColor(selected ? NAVY : MUTED);
            FontMetrics fm = g2.getFontMetrics();
            int x = (getWidth() - fm.stringWidth(getText())) / 2;
            int y = (getHeight() - fm.getHeight()) / 2 + fm.getAscent() - 2;
            g2.drawString(getText(), x, y);
            g2.setColor(LINE);
            g2.fillRect(0, getHeight() - 1, getWidth(), 1);
            if (selected) {
                g2.setColor(BLUE);
                g2.fillRect(0, getHeight() - 3, getWidth(), 3);
            }
            g2.dispose();
        }
    }

    private static void paintHint(JTextComponent c, Graphics g, String hint) {
        if (hint == null || hint.isEmpty() || c.getDocument().getLength() > 0) {
            return;
        }
        Graphics2D g2 = (Graphics2D) g.create();
        g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g2.setColor(new Color(150, 160, 176));
        g2.setFont(c.getFont());
        Insets in = c.getInsets();
        FontMetrics fm = g2.getFontMetrics();
        g2.drawString(hint, in.left, (c.getHeight() - fm.getHeight()) / 2 + fm.getAscent());
        g2.dispose();
    }

    private static class HintField extends JTextField {
        private final String hint;

        HintField(String hint) {
            this.hint = hint;
        }

        @Override
        protected void paintComponent(Graphics g) {
            super.paintComponent(g);
            paintHint(this, g, hint);
        }
    }

    private static class HintPassword extends JPasswordField {
        private final String hint;

        HintPassword(String hint) {
            this.hint = hint;
        }

        @Override
        protected void paintComponent(Graphics g) {
            super.paintComponent(g);
            paintHint(this, g, hint);
        }
    }

    /** Login-style input: icon, small caption, borderless text field. */
    private static class IconField extends JPanel {
        IconField(String icon, String label, JTextComponent input, JComponent trailing) {
            super(new BorderLayout(12, 0));
            setBackground(Color.WHITE);
            setBorder(fieldBorder(FIELD_LINE));
            setPreferredSize(new Dimension(300, 62));
            setMaximumSize(new Dimension(Integer.MAX_VALUE, 62));
            setAlignmentX(Component.LEFT_ALIGNMENT);

            add(new JLabel(Icons.of(icon, 20, MUTED)), BorderLayout.WEST);

            JPanel mid = new JPanel();
            mid.setOpaque(false);
            mid.setLayout(new BoxLayout(mid, BoxLayout.Y_AXIS));
            JLabel l = new JLabel(label);
            l.setFont(f(Font.BOLD, 11));
            l.setForeground(TEXT);
            l.setAlignmentX(Component.LEFT_ALIGNMENT);
            input.setBorder(null);
            input.setOpaque(false);
            input.setFont(f(Font.PLAIN, 14));
            input.setForeground(TEXT);
            input.setAlignmentX(Component.LEFT_ALIGNMENT);
            input.setMaximumSize(new Dimension(Integer.MAX_VALUE, 24));
            input.setPreferredSize(new Dimension(200, 24));
            mid.add(Box.createVerticalGlue());
            mid.add(l);
            mid.add(Box.createVerticalStrut(2));
            mid.add(input);
            mid.add(Box.createVerticalGlue());
            add(mid, BorderLayout.CENTER);
            if (trailing != null) {
                add(trailing, BorderLayout.EAST);
            }
            input.addFocusListener(new FocusAdapter() {
                @Override
                public void focusGained(FocusEvent e) {
                    setBorder(fieldBorder(BLUE));
                }

                @Override
                public void focusLost(FocusEvent e) {
                    setBorder(fieldBorder(FIELD_LINE));
                }
            });
        }
    }

    /** Time input with a clock button that opens a list of times in 15-minute steps. */
    private static class TimeBox extends JPanel {
        final HintField field = new HintField("e.g. 8:00 AM");

        TimeBox(String initial) {
            super(new BorderLayout(6, 0));
            setBackground(Color.WHITE);
            setBorder(fieldBorder(FIELD_LINE));
            setPreferredSize(new Dimension(150, 40));
            setMaximumSize(new Dimension(Integer.MAX_VALUE, 40));

            field.setBorder(null);
            field.setOpaque(false);
            field.setFont(f(Font.PLAIN, 14));
            field.setForeground(TEXT);
            field.setText(initial);

            JLabel clock = new JLabel(Icons.of("clock", 18, MUTED));
            clock.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            clock.setToolTipText("Pick a time");
            clock.addMouseListener(new MouseAdapter() {
                @Override
                public void mouseClicked(MouseEvent e) {
                    showPicker();
                }
            });
            add(field, BorderLayout.CENTER);
            add(clock, BorderLayout.EAST);

            field.addFocusListener(new FocusAdapter() {
                @Override
                public void focusGained(FocusEvent e) {
                    setBorder(fieldBorder(BLUE));
                }

                @Override
                public void focusLost(FocusEvent e) {
                    // Tidy valid input ("830pm" -> "8:30 PM"); leave invalid input for the user to fix.
                    try {
                        field.setText(Times.format(Times.parse(field.getText())));
                        setBorder(fieldBorder(FIELD_LINE));
                    } catch (IllegalArgumentException ex) {
                        setBorder(fieldBorder(field.getText().trim().isEmpty() ? FIELD_LINE : DANGER));
                    }
                }
            });
        }

        LocalTime value() {
            return Times.parse(field.getText());
        }

        void setInvalid(boolean bad) {
            setBorder(fieldBorder(bad ? DANGER : FIELD_LINE));
        }

        @Override
        public boolean requestFocusInWindow() {
            return field.requestFocusInWindow();
        }

        private void showPicker() {
            DefaultListModel<String> model = new DefaultListModel<>();
            for (int m = 6 * 60; m <= 22 * 60; m += 15) {
                model.addElement(Times.format(LocalTime.of(m / 60, m % 60)));
            }
            JList<String> list = new JList<>(model);
            list.setFont(f(Font.PLAIN, 13));
            list.setFixedCellHeight(26);
            try {
                list.setSelectedValue(Times.format(Times.parse(field.getText())), true);
            } catch (IllegalArgumentException ignored) {
                list.setSelectedValue("8:00 AM", true);
            }
            JScrollPane sp = new JScrollPane(list);
            sp.setPreferredSize(new Dimension(Math.max(getWidth(), 130), 190));
            JPopupMenu popup = new JPopupMenu();
            popup.add(sp);
            list.addMouseListener(new MouseAdapter() {
                @Override
                public void mouseClicked(MouseEvent e) {
                    int i = list.locationToIndex(e.getPoint());
                    if (i >= 0) {
                        field.setText(model.get(i));
                        setBorder(fieldBorder(FIELD_LINE));
                        popup.setVisible(false);
                    }
                }
            });
            popup.show(this, 0, getHeight());
        }
    }

    private static class Avatar extends JComponent {
        private final String initials;

        Avatar(String initials) {
            this.initials = initials;
            setPreferredSize(new Dimension(40, 40));
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            g2.setColor(BLUE);
            g2.fillOval(0, 0, getWidth(), getHeight());
            g2.setColor(Color.WHITE);
            g2.setFont(f(Font.BOLD, 14));
            FontMetrics fm = g2.getFontMetrics();
            g2.drawString(initials, (getWidth() - fm.stringWidth(initials)) / 2,
                    (getHeight() - fm.getHeight()) / 2 + fm.getAscent());
            g2.dispose();
        }
    }

    private static class BarChart extends JPanel {
        private final String[] labels;
        private final int[] values;

        BarChart(String[] labels, int[] values) {
            this.labels = labels;
            this.values = values;
            setBackground(Color.WHITE);
            setPreferredSize(new Dimension(400, 230));
        }

        @Override
        protected void paintComponent(Graphics g) {
            super.paintComponent(g);
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);

            int max = 3;
            for (int v : values) {
                max = Math.max(max, v);
            }
            int step = max <= 6 ? 1 : (int) Math.ceil(max / 5.0);
            int yMax = ((max + step - 1) / step) * step;

            int left = 38, right = 12, top = 12, bottom = 28;
            int plotW = getWidth() - left - right;
            int plotH = getHeight() - top - bottom;
            g2.setFont(f(Font.PLAIN, 11));
            FontMetrics fm = g2.getFontMetrics();

            for (int t = 0; t <= yMax; t += step) {
                int y = top + plotH - (int) Math.round((double) t * plotH / yMax);
                g2.setColor(new Color(232, 238, 246));
                g2.drawLine(left, y, left + plotW, y);
                g2.setColor(MUTED);
                String s = String.valueOf(t);
                g2.drawString(s, left - 10 - fm.stringWidth(s), y + fm.getAscent() / 2 - 1);
            }
            double slot = (double) plotW / values.length;
            for (int i = 0; i < values.length; i++) {
                double cx = left + slot * (i + 0.5);
                int bw = (int) Math.min(34, slot * 0.5);
                int bh = (int) Math.round((double) values[i] * plotH / yMax);
                if (bh > 0) {
                    g2.setColor(BLUE);
                    g2.fillRoundRect((int) (cx - bw / 2.0), top + plotH - bh, bw, bh, 6, 6);
                    g2.fillRect((int) (cx - bw / 2.0), top + plotH - Math.min(bh, 6), bw, Math.min(bh, 6));
                }
                g2.setColor(MUTED);
                g2.drawString(labels[i], (int) (cx - fm.stringWidth(labels[i]) / 2.0), getHeight() - 8);
            }
            g2.dispose();
        }
    }

    // ==================================================================
    // WEEK CALENDAR  (time grid with hour lines + class blocks)
    // ==================================================================

    private static class WeekCalendar extends JPanel implements Scrollable {
        interface Listener {
            void classClicked(ClassItem item);
        }

        private static final int GUTTER = 74;
        private static final int TOP_PAD = 14;
        private static final int BOTTOM_PAD = 14;
        private static final int MIN_HOUR_H = 60;
        private static final Color GRID = new Color(226, 232, 242);
        private static final Color GRID_SOFT = new Color(240, 244, 250);

        private static class Hit {
            final Rectangle2D area;
            final ClassItem item;

            Hit(Rectangle2D area, ClassItem item) {
                this.area = area;
                this.item = item;
            }
        }

        private List<ClassItem> items = new ArrayList<>();
        private LocalDate weekStart = mondayOf(LocalDate.now());
        private final Map<String, Integer> colorOf = new HashMap<>();
        private int startHour = 7;
        private int endHour = 18;
        private final List<Hit> hits = new ArrayList<>();
        private Listener listener;
        final Header header = new Header();
        private javax.swing.Timer clock;

        WeekCalendar() {
            setBackground(Color.WHITE);
            setToolTipText("");
            addMouseListener(new MouseAdapter() {
                @Override
                public void mouseClicked(MouseEvent e) {
                    Hit h = hitAt(e.getPoint());
                    if (h != null && listener != null) {
                        listener.classClicked(h.item);
                    }
                }
            });
            addMouseMotionListener(new MouseMotionAdapter() {
                @Override
                public void mouseMoved(MouseEvent e) {
                    setCursor(Cursor.getPredefinedCursor(hitAt(e.getPoint()) != null
                            ? Cursor.HAND_CURSOR : Cursor.DEFAULT_CURSOR));
                }
            });
        }

        void setListener(Listener l) {
            listener = l;
        }

        void setData(List<ClassItem> data, LocalDate ws) {
            items = new ArrayList<>(data);
            weekStart = ws;
            startHour = 7;
            endHour = 18;
            TreeSet<String> codes = new TreeSet<>();
            for (ClassItem c : items) {
                startHour = Math.min(startHour, c.startT.getHour());
                endHour = Math.max(endHour, c.endT.getHour() + (c.endT.getMinute() > 0 ? 1 : 0));
                codes.add(c.code.toUpperCase(Locale.ROOT));
            }
            colorOf.clear();
            int i = 0;
            for (String code : codes) {
                colorOf.put(code, i++ % FILLS.length);
            }
            revalidate();
            repaint();
            header.repaint();
        }

        @Override
        public void addNotify() {
            super.addNotify();
            clock = new javax.swing.Timer(60_000, e -> repaint());
            clock.start();
        }

        @Override
        public void removeNotify() {
            if (clock != null) {
                clock.stop();
            }
            super.removeNotify();
        }

        private Hit hitAt(Point p) {
            for (int i = hits.size() - 1; i >= 0; i--) {
                if (hits.get(i).area.contains(p)) {
                    return hits.get(i);
                }
            }
            return null;
        }

        @Override
        public String getToolTipText(MouseEvent e) {
            Hit h = hitAt(e.getPoint());
            if (h == null) {
                return null;
            }
            ClassItem c = h.item;
            return "<html><b>" + escapeHtml(c.code) + "</b> \u2013 " + escapeHtml(c.name) + "<br>"
                    + c.day + ", " + Times.range(c.startT, c.endT)
                    + (c.roomLabel().isEmpty() ? "" : "<br>" + escapeHtml(c.roomLabel()))
                    + (c.instructor.isEmpty() ? "" : "<br>" + escapeHtml(c.instructor))
                    + "<br>" + escapeHtml(c.type) + "</html>";
        }

        @Override
        public Dimension getPreferredSize() {
            return new Dimension(700, TOP_PAD + (endHour - startHour) * MIN_HOUR_H + BOTTOM_PAD);
        }

        @Override
        protected void paintComponent(Graphics g) {
            super.paintComponent(g);
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);

            int w = getWidth();
            int h = getHeight();
            int hours = endHour - startHour;
            double hh = (h - TOP_PAD - BOTTOM_PAD) / (double) hours;
            double cw = (w - GUTTER) / 7.0;
            LocalDate today = LocalDate.now();

            // highlight today's column
            for (int d = 0; d < 7; d++) {
                if (weekStart.plusDays(d).equals(today)) {
                    g2.setColor(new Color(240, 246, 255));
                    g2.fill(new Rectangle2D.Double(GUTTER + d * cw, TOP_PAD, cw, hours * hh));
                }
            }

            // hour lines + labels, faint half-hour lines
            g2.setFont(f(Font.PLAIN, 11));
            FontMetrics fm = g2.getFontMetrics();
            Stroke solid = g2.getStroke();
            Stroke dashed = new BasicStroke(1f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_MITER, 10f,
                    new float[]{2f, 4f}, 0f);
            for (int i = 0; i <= hours; i++) {
                int y = (int) Math.round(TOP_PAD + i * hh);
                g2.setStroke(solid);
                g2.setColor(GRID);
                g2.drawLine(GUTTER, y, w, y);
                String label = Times.format(LocalTime.of((startHour + i) % 24, 0));
                g2.setColor(MUTED);
                g2.drawString(label, GUTTER - 10 - fm.stringWidth(label), y + fm.getAscent() / 2 - 1);
                if (i < hours) {
                    int yh = (int) Math.round(TOP_PAD + (i + 0.5) * hh);
                    g2.setStroke(dashed);
                    g2.setColor(GRID_SOFT);
                    g2.drawLine(GUTTER, yh, w, yh);
                }
            }
            g2.setStroke(solid);

            // vertical day separators
            g2.setColor(GRID);
            for (int d = 0; d <= 7; d++) {
                int x = (int) Math.round(GUTTER + d * cw);
                g2.drawLine(x, TOP_PAD, x, (int) Math.round(TOP_PAD + hours * hh));
            }

            // class blocks (overlapping classes share the column side by side)
            hits.clear();
            for (int d = 0; d < 7; d++) {
                String dayName = DAYS.get(d);
                List<ClassItem> list = new ArrayList<>();
                for (ClassItem c : items) {
                    if (c.day.equals(dayName)) {
                        list.add(c);
                    }
                }
                list.sort(Comparator.comparing((ClassItem c) -> c.startT).thenComparing(c -> c.endT));

                int i = 0;
                while (i < list.size()) {
                    List<ClassItem> cluster = new ArrayList<>();
                    cluster.add(list.get(i));
                    LocalTime clusterEnd = list.get(i).endT;
                    int j = i + 1;
                    while (j < list.size() && list.get(j).startT.isBefore(clusterEnd)) {
                        cluster.add(list.get(j));
                        if (list.get(j).endT.isAfter(clusterEnd)) {
                            clusterEnd = list.get(j).endT;
                        }
                        j++;
                    }
                    List<LocalTime> laneEnds = new ArrayList<>();
                    int[] lane = new int[cluster.size()];
                    for (int k = 0; k < cluster.size(); k++) {
                        ClassItem c = cluster.get(k);
                        int l = 0;
                        while (l < laneEnds.size() && laneEnds.get(l).isAfter(c.startT)) {
                            l++;
                        }
                        if (l == laneEnds.size()) {
                            laneEnds.add(c.endT);
                        } else {
                            laneEnds.set(l, c.endT);
                        }
                        lane[k] = l;
                    }
                    int lanes = laneEnds.size();
                    double laneW = (cw - 6) / lanes;
                    for (int k = 0; k < cluster.size(); k++) {
                        ClassItem c = cluster.get(k);
                        double x = GUTTER + d * cw + 3 + lane[k] * laneW;
                        double y1 = yAt(c.startT, hh) + 1;
                        double y2 = Math.max(yAt(c.endT, hh) - 1, y1 + 16);
                        int ci = colorOf.getOrDefault(c.code.toUpperCase(Locale.ROOT), 0);
                        drawBlock(g2, c, x, y1, laneW - (lanes > 1 ? 2 : 0), y2, ci);
                        hits.add(new Hit(new Rectangle2D.Double(x, y1, laneW, y2 - y1), c));
                    }
                    i = j;
                }
            }

            // "now" indicator
            LocalTime nowT = LocalTime.now();
            for (int d = 0; d < 7; d++) {
                if (weekStart.plusDays(d).equals(today)
                        && nowT.getHour() >= startHour && nowT.getHour() < endHour) {
                    double y = yAt(nowT, hh);
                    g2.setColor(new Color(229, 57, 53));
                    g2.setStroke(new BasicStroke(1.6f));
                    g2.draw(new Line2D.Double(GUTTER + d * cw, y, GUTTER + (d + 1) * cw, y));
                    g2.fill(new Ellipse2D.Double(GUTTER + d * cw - 4, y - 4, 8, 8));
                }
            }
            g2.dispose();
        }

        private double yAt(LocalTime t, double hh) {
            double minutes = t.getHour() * 60 + t.getMinute();
            return TOP_PAD + (minutes - startHour * 60) / 60.0 * hh;
        }

        private void drawBlock(Graphics2D g2, ClassItem c, double x, double y1, double w, double y2, int ci) {
            RoundRectangle2D rr = new RoundRectangle2D.Double(x, y1, w, y2 - y1, 8, 8);
            g2.setColor(FILLS[ci]);
            g2.fill(rr);
            Shape old = g2.getClip();
            g2.clip(rr);
            g2.setColor(STROKES[ci]);
            g2.fill(new Rectangle2D.Double(x, y1, 4, y2 - y1));
            g2.setClip(old);
            g2.setColor(STROKES[ci]);
            g2.setStroke(new BasicStroke(1f));
            g2.draw(rr);

            g2.clip(new Rectangle2D.Double(x + 6, y1, Math.max(w - 8, 1), y2 - y1));
            String[] lines = {c.code, c.name, Times.range(c.startT, c.endT), c.roomLabel(), c.instructor};
            Font[] fonts = {f(Font.BOLD, 11), f(Font.PLAIN, 10), f(Font.PLAIN, 10), f(Font.PLAIN, 10), f(Font.PLAIN, 10)};
            double ty = y1 + 4;
            for (int i = 0; i < lines.length; i++) {
                if (lines[i] == null || lines[i].isBlank()) {
                    continue;
                }
                FontMetrics fm = g2.getFontMetrics(fonts[i]);
                if (i > 0 && ty + fm.getHeight() > y2 + 1) {
                    break;
                }
                g2.setFont(fonts[i]);
                g2.setColor(i == 0 ? NAVY : TEXT);
                g2.drawString(ellipsize(lines[i], fm, (int) w - 14), (float) (x + 9), (float) (ty + fm.getAscent()));
                ty += fm.getHeight() + (i == 0 ? 1 : 0);
            }
            g2.setClip(old);
        }

        private static String ellipsize(String s, FontMetrics fm, int maxWidth) {
            if (fm.stringWidth(s) <= maxWidth) {
                return s;
            }
            String dots = "\u2026";
            int end = s.length();
            while (end > 1 && fm.stringWidth(s.substring(0, end) + dots) > maxWidth) {
                end--;
            }
            return s.substring(0, end) + dots;
        }

        // --- Scrollable: follow the viewport width, fill its height when there is room
        @Override
        public Dimension getPreferredScrollableViewportSize() {
            return new Dimension(700, 420);
        }

        @Override
        public int getScrollableUnitIncrement(Rectangle r, int orientation, int direction) {
            return 20;
        }

        @Override
        public int getScrollableBlockIncrement(Rectangle r, int orientation, int direction) {
            return Math.max(r.height - 20, 20);
        }

        @Override
        public boolean getScrollableTracksViewportWidth() {
            return true;
        }

        @Override
        public boolean getScrollableTracksViewportHeight() {
            return getParent() instanceof JViewport && getParent().getHeight() > getPreferredSize().height;
        }

        /** Sticky day-name row that lines up with the grid columns. */
        class Header extends JPanel {
            Header() {
                setBackground(Color.WHITE);
                setPreferredSize(new Dimension(700, 54));
            }

            @Override
            protected void paintComponent(Graphics g) {
                super.paintComponent(g);
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
                int w = getWidth();
                double cw = (w - GUTTER) / 7.0;
                LocalDate today = LocalDate.now();
                for (int d = 0; d < 7; d++) {
                    LocalDate date = weekStart.plusDays(d);
                    boolean isToday = date.equals(today);
                    double cx = GUTTER + (d + 0.5) * cw;

                    String name = DAYS.get(d);
                    g2.setFont(f(Font.BOLD, 13));
                    g2.setColor(isToday ? BLUE : NAVY);
                    FontMetrics fm = g2.getFontMetrics();
                    g2.drawString(name, (int) (cx - fm.stringWidth(name) / 2.0), 22);

                    String ds = date.format(DateTimeFormatter.ofPattern("MMM d", Locale.ENGLISH));
                    g2.setFont(f(isToday ? Font.BOLD : Font.PLAIN, 12));
                    g2.setColor(isToday ? BLUE : MUTED);
                    fm = g2.getFontMetrics();
                    g2.drawString(ds, (int) (cx - fm.stringWidth(ds) / 2.0), 40);

                    g2.setColor(GRID);
                    int x = (int) Math.round(GUTTER + d * cw);
                    g2.drawLine(x, 6, x, getHeight());
                }
                g2.setColor(GRID);
                g2.drawLine((int) Math.round(GUTTER + 7 * cw), 6, (int) Math.round(GUTTER + 7 * cw), getHeight());
                g2.drawLine(0, getHeight() - 1, w, getHeight() - 1);
                g2.dispose();
            }
        }
    }

    // ==================================================================
    // VECTOR ICONS (24x24 design grid, no image files needed)
    // ==================================================================

    private static final class Icons {
        private static Path2D poly(double... p) {
            Path2D path = new Path2D.Double();
            path.moveTo(p[0], p[1]);
            for (int i = 2; i < p.length; i += 2) {
                path.lineTo(p[i], p[i + 1]);
            }
            return path;
        }

        static Icon of(String name, int size, Color color) {
            return new Icon() {
                @Override
                public int getIconWidth() {
                    return size;
                }

                @Override
                public int getIconHeight() {
                    return size;
                }

                @Override
                public void paintIcon(Component c, Graphics g, int x, int y) {
                    Graphics2D g2 = (Graphics2D) g.create();
                    g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                    g2.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
                    g2.translate(x, y);
                    double s = size / 24.0;
                    g2.scale(s, s);
                    g2.setColor(color);
                    g2.setStroke(new BasicStroke(2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                    switch (name) {
                        case "home": {
                            Path2D p = poly(3, 12, 12, 3, 21, 12, 18, 12, 18, 21, 6, 21, 6, 12);
                            p.closePath();
                            g2.fill(p);
                            g2.draw(p);
                            break;
                        }
                        case "calendar":
                            g2.draw(new RoundRectangle2D.Double(3, 5, 18, 16, 4, 4));
                            g2.draw(new Line2D.Double(3, 10, 21, 10));
                            g2.draw(new Line2D.Double(8, 3, 8, 7));
                            g2.draw(new Line2D.Double(16, 3, 16, 7));
                            break;
                        case "search":
                            g2.draw(new Ellipse2D.Double(4, 4, 12, 12));
                            g2.draw(new Line2D.Double(14, 14, 20, 20));
                            break;
                        case "chart":
                            g2.setStroke(new BasicStroke(3.2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                            g2.draw(new Line2D.Double(6, 20, 6, 12));
                            g2.draw(new Line2D.Double(12, 20, 12, 5));
                            g2.draw(new Line2D.Double(18, 20, 18, 9));
                            break;
                        case "gear":
                            g2.draw(new Ellipse2D.Double(6, 6, 12, 12));
                            g2.draw(new Ellipse2D.Double(9.5, 9.5, 5, 5));
                            g2.setStroke(new BasicStroke(3f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_ROUND));
                            for (int k = 0; k < 8; k++) {
                                double a = k * Math.PI / 4;
                                g2.draw(new Line2D.Double(12 + 6.5 * Math.cos(a), 12 + 6.5 * Math.sin(a),
                                        12 + 10 * Math.cos(a), 12 + 10 * Math.sin(a)));
                            }
                            break;
                        case "info":
                            g2.draw(new Ellipse2D.Double(3, 3, 18, 18));
                            g2.draw(new Line2D.Double(12, 11, 12, 17));
                            g2.fill(new Ellipse2D.Double(11, 6.5, 2, 2));
                            break;
                        case "logout":
                            g2.draw(poly(10, 3, 5, 3, 3, 5, 3, 19, 5, 21, 10, 21));
                            g2.draw(poly(16, 7, 21, 12, 16, 17));
                            g2.draw(new Line2D.Double(21, 12, 9, 12));
                            break;
                        case "mail":
                            g2.draw(new RoundRectangle2D.Double(3, 5, 18, 14, 4, 4));
                            g2.draw(poly(3.5, 7.5, 12, 13.5, 20.5, 7.5));
                            break;
                        case "lock":
                            g2.draw(new RoundRectangle2D.Double(5, 11, 14, 10, 4, 4));
                            g2.draw(new Arc2D.Double(8, 3, 8, 8, 0, 180, Arc2D.OPEN));
                            g2.draw(new Line2D.Double(8, 7, 8, 11));
                            g2.draw(new Line2D.Double(16, 7, 16, 11));
                            break;
                        case "user":
                            g2.draw(new Ellipse2D.Double(8, 3, 8, 8));
                            g2.draw(new Arc2D.Double(4, 14, 16, 14, 0, 180, Arc2D.OPEN));
                            break;
                        case "eye":
                        case "eyeoff": {
                            Path2D p = new Path2D.Double();
                            p.moveTo(2, 12);
                            p.quadTo(12, 2, 22, 12);
                            p.quadTo(12, 22, 2, 12);
                            g2.draw(p);
                            g2.draw(new Ellipse2D.Double(9, 9, 6, 6));
                            if (name.equals("eyeoff")) {
                                g2.draw(new Line2D.Double(4, 20, 20, 4));
                            }
                            break;
                        }
                        case "clock":
                            g2.draw(new Ellipse2D.Double(3, 3, 18, 18));
                            g2.draw(poly(12, 7, 12, 12, 16, 14));
                            break;
                        case "cap": {
                            Path2D d = poly(12, 4, 23, 9.5, 12, 15, 1, 9.5);
                            d.closePath();
                            g2.fill(d);
                            g2.draw(poly(6, 13, 6, 17.5));
                            Path2D base = new Path2D.Double();
                            base.moveTo(6, 17.5);
                            base.quadTo(12, 21.5, 18, 17.5);
                            g2.draw(base);
                            g2.draw(poly(18, 13, 18, 17.5));
                            g2.draw(poly(22, 10.5, 22, 16));
                            break;
                        }
                        case "prev":
                            g2.draw(poly(15, 5, 8, 12, 15, 19));
                            break;
                        case "next":
                            g2.draw(poly(9, 5, 16, 12, 9, 19));
                            break;
                        default:
                            break;
                    }
                    g2.dispose();
                }
            };
        }
    }
}
