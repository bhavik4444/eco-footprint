package com.ecofootprint.desktop;

import com.ecofootprint.exception.InvalidActivityException;
import com.ecofootprint.model.Activity;
import com.ecofootprint.model.ActivityFactory;
import com.ecofootprint.model.Category;
import com.ecofootprint.model.EmissionFactor;
import com.ecofootprint.model.EmissionFactors;
import com.ecofootprint.service.FootprintCalculator;
import com.ecofootprint.service.FootprintReport;
import com.ecofootprint.service.Tip;

import javax.swing.BorderFactory;
import javax.swing.DefaultComboBoxModel;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;
import javax.swing.WindowConstants;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GridLayout;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.awt.event.KeyAdapter;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * [Unit V - GUI Programming with Swing]
 *
 * An offline desktop version of the calculator that re-uses the SAME model and
 * service classes as the website - proof that the business logic is separate
 * from the user interface.
 *
 * Covers:
 *  - Swing components: JFrame, JPanel, JLabel, JTextField, JTextArea, JButton,
 *    JComboBox, JCheckBox, JScrollPane
 *  - Layout managers: BorderLayout (whole window), GridLayout (form),
 *    FlowLayout (button row)
 *  - Delegation event model: a component (event SOURCE) fires an EVENT object
 *    to a registered LISTENER.
 *      * ActionListener   - buttons and combo box (anonymous class + lambda)
 *      * KeyAdapter       - Enter key adds an activity, letters are blocked
 *      * MouseAdapter     - hover effect + status-bar help text
 *    Adapter classes let us override only the one method we need instead of
 *    every method of KeyListener / MouseListener.
 *
 * Run with:  java -cp target/eco-footprint.jar com.ecofootprint.desktop.EcoFootprintDesktop
 */
public class EcoFootprintDesktop extends JFrame {

    private static final Color GREEN = new Color(34, 110, 60);

    private final JComboBox<Category> categoryBox = new JComboBox<>(Category.values());
    private final JComboBox<FactorItem> activityBox = new JComboBox<>();
    private final JTextField quantityField = new JTextField(8);
    private final JLabel unitLabel = new JLabel("km");
    private final JCheckBox optionBox = new JCheckBox("Locally sourced / second-hand");
    private final JTextArea output = new JTextArea(14, 46);
    private final JLabel status = new JLabel(" Ready");
    private final JLabel totalLabel = new JLabel("0.00 kg CO2e", JLabel.CENTER);

    private final List<Activity> activities = new ArrayList<>();   // [Collections] ArrayList
    private final FootprintCalculator calculator = new FootprintCalculator();

    public EcoFootprintDesktop() {
        super("Eco Footprint - Desktop Calculator");
        setDefaultCloseOperation(WindowConstants.EXIT_ON_CLOSE);
        setLayout(new BorderLayout(8, 8));                          // BorderLayout: N, S, E, W, CENTER

        // ---- NORTH: title + running total
        JPanel header = new JPanel(new GridLayout(2, 1));
        JLabel title = new JLabel("Eco Footprint", JLabel.CENTER);
        title.setFont(new Font("SansSerif", Font.BOLD, 22));
        title.setForeground(GREEN);
        totalLabel.setFont(new Font("SansSerif", Font.BOLD, 16));
        header.add(title);
        header.add(totalLabel);
        add(header, BorderLayout.NORTH);

        // ---- WEST: the form, laid out with GridLayout (rows x 2 columns)
        JPanel form = new JPanel(new GridLayout(5, 2, 6, 6));
        form.setBorder(BorderFactory.createTitledBorder("Log an activity"));
        form.add(new JLabel("Category:"));
        form.add(categoryBox);
        form.add(new JLabel("Activity:"));
        form.add(activityBox);
        form.add(new JLabel("Quantity:"));
        JPanel qty = new JPanel(new FlowLayout(FlowLayout.LEFT, 4, 0));
        qty.add(quantityField);
        qty.add(unitLabel);
        form.add(qty);
        form.add(new JLabel("Option:"));
        form.add(optionBox);
        form.add(new JLabel("Date:"));
        form.add(new JLabel(LocalDate.now().toString()));
        add(form, BorderLayout.WEST);

        // ---- CENTER: results area
        output.setEditable(false);
        output.setFont(new Font("Monospaced", Font.PLAIN, 13));
        output.setText("Add today's activities, then press Calculate.\n");
        add(new JScrollPane(output), BorderLayout.CENTER);

        // ---- SOUTH: buttons in a FlowLayout + status bar
        JButton addBtn = new JButton("Add");
        JButton calcBtn = new JButton("Calculate");
        JButton clearBtn = new JButton("Clear");
        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.CENTER, 12, 6));
        buttons.add(addBtn);
        buttons.add(calcBtn);
        buttons.add(clearBtn);
        JPanel south = new JPanel(new BorderLayout());
        south.add(buttons, BorderLayout.CENTER);
        south.add(status, BorderLayout.SOUTH);
        add(south, BorderLayout.SOUTH);

        // ================= EVENT HANDLING (delegation event model) =================

        // 1) Anonymous inner class implementing ActionListener
        addBtn.addActionListener(new ActionListener() {
            @Override
            public void actionPerformed(ActionEvent e) {
                addActivity();
            }
        });

        // 2) Lambda expressions (ActionListener has a single method -> functional interface)
        calcBtn.addActionListener(e -> showReport());
        clearBtn.addActionListener(e -> {
            activities.clear();
            output.setText("Cleared.\n");
            updateTotal();
        });
        categoryBox.addActionListener(e -> refreshActivityChoices());
        activityBox.addActionListener(e -> {
            FactorItem item = (FactorItem) activityBox.getSelectedItem();
            if (item != null) unitLabel.setText(item.factor.unit());
        });

        // 3) KeyAdapter: only override keyTyped + keyPressed, not all of KeyListener
        quantityField.addKeyListener(new KeyAdapter() {
            @Override
            public void keyTyped(KeyEvent e) {
                char c = e.getKeyChar();
                if (!Character.isDigit(c) && c != '.' && c != KeyEvent.VK_BACK_SPACE) {
                    e.consume();                                   // block letters
                    status.setText(" Only numbers are allowed in Quantity");
                }
            }

            @Override
            public void keyPressed(KeyEvent e) {
                if (e.getKeyCode() == KeyEvent.VK_ENTER) {
                    addActivity();
                }
            }
        });

        // 4) MouseAdapter: hover effect and help text on each button
        MouseAdapter hover = new MouseAdapter() {
            @Override
            public void mouseEntered(MouseEvent e) {
                JButton b = (JButton) e.getSource();               // the event SOURCE
                b.setForeground(GREEN);
                status.setText(" " + helpFor(b.getText()));
            }

            @Override
            public void mouseExited(MouseEvent e) {
                ((JButton) e.getSource()).setForeground(Color.BLACK);
                status.setText(" Ready");
            }
        };
        addBtn.addMouseListener(hover);
        calcBtn.addMouseListener(hover);
        clearBtn.addMouseListener(hover);

        refreshActivityChoices();
        pack();
        setLocationRelativeTo(null);
    }

    private void refreshActivityChoices() {
        Category c = (Category) categoryBox.getSelectedItem();
        DefaultComboBoxModel<FactorItem> model = new DefaultComboBoxModel<>();
        for (Map.Entry<String, EmissionFactor> e : EmissionFactors.of(c).entrySet()) {
            model.addElement(new FactorItem(e.getValue()));
        }
        activityBox.setModel(model);
        unitLabel.setText(model.getSize() > 0 ? model.getElementAt(0).factor.unit() : "");
        optionBox.setText(switch (c) {
            case FOOD -> "Locally sourced";
            case SHOPPING -> "Second-hand";
            case ENERGY -> "Shared by 2 people";
            default -> "(not used)";
        });
        optionBox.setEnabled(c != Category.TRAVEL);
    }

    private void addActivity() {
        try {
            double qty = Double.parseDouble(quantityField.getText().trim());   // may throw NumberFormatException
            Category c = (Category) categoryBox.getSelectedItem();
            FactorItem item = (FactorItem) activityBox.getSelectedItem();
            String option = optionBox.isSelected() ? (c == Category.ENERGY ? "2" : "true") : null;
            Activity a = ActivityFactory.create(c, "desktop", LocalDate.now(), item.factor.key(), qty, option);
            activities.add(a);
            output.append(String.format("+ %-50s %8.2f kg%n", a.describe(), a.calculateEmission()));
            quantityField.setText("");
            status.setText(" Added: " + a.getClass().getSimpleName());
            updateTotal();
        } catch (NumberFormatException ex) {
            JOptionPane.showMessageDialog(this, "Please enter a valid number", "Invalid input",
                    JOptionPane.WARNING_MESSAGE);
        } catch (InvalidActivityException ex) {
            JOptionPane.showMessageDialog(this, ex.getMessage(), "Invalid activity",
                    JOptionPane.WARNING_MESSAGE);
        } finally {
            quantityField.requestFocusInWindow();
        }
    }

    private void showReport() {
        if (activities.isEmpty()) {
            status.setText(" Add at least one activity first");
            return;
        }
        FootprintReport r = calculator.report(activities, 1, 6.3);
        StringBuilder sb = new StringBuilder();
        sb.append("\n========== TODAY'S FOOTPRINT ==========\n");
        sb.append(String.format("Total     : %.2f kg CO2e%n", r.getTotalKg()));
        sb.append(String.format("Verdict   : %s - %s%n", r.getRating().getLabel(),
                r.getRating().isGood() ? "GOOD" : "NEEDS IMPROVEMENT"));
        sb.append("            ").append(r.getRating().getMessage()).append('\n');
        sb.append(String.format("Per year  : %.2f tonnes if every day is like this%n", r.projectedTonnesPerYear()));
        sb.append("\nBy category:\n");
        r.getBreakdown().forEach((cat, kg) -> sb.append(String.format("  %-12s %8.2f kg%n", cat.getLabel(), kg)));
        sb.append("\nTips:\n");
        for (Tip t : r.getTips()) {
            sb.append("  * ").append(t.title());
            if (t.savingKg() > 0) sb.append(String.format(" (save %.2f kg)", t.savingKg()));
            sb.append('\n');
        }
        output.append(sb.toString());
        totalLabel.setForeground(Color.decode(r.getRating().getColor()));
    }

    private void updateTotal() {
        totalLabel.setText(String.format("%.2f kg CO2e today", calculator.calculate(activities)));
    }

    private static String helpFor(String button) {
        return switch (button) {
            case "Add" -> "Add this activity to today's list (or press Enter)";
            case "Calculate" -> "Show total, verdict and tips";
            default -> "Remove all activities";
        };
    }

    /** Wrapper so the combo box shows the friendly label. */
    private static final class FactorItem {
        final EmissionFactor factor;

        FactorItem(EmissionFactor factor) {
            this.factor = factor;
        }

        @Override
        public String toString() {
            return factor.label();
        }
    }

    public static void main(String[] args) {
        // Swing is not thread-safe: build the UI on the Event Dispatch Thread
        SwingUtilities.invokeLater(() -> new EcoFootprintDesktop().setVisible(true));
    }
}
