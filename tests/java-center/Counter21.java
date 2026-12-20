import javax.swing.*;
public class Counter21 {
    private static int count;
    public static void main(String[] args){
        SwingUtilities.invokeLater(() -> {
            JFrame frame=new JFrame("Счётчик");
            JPanel panel=new JPanel();
            JLabel label=new JLabel("Счёт 0");
            JButton more=new JButton("Прибавить");
            JButton clear=new JButton("Сбросить");
            more.addActionListener(event -> label.setText("Счёт "+(++count)));
            clear.addActionListener(event -> { count=0; label.setText("Счёт 0"); });
            panel.add(label);
            panel.add(more);
            panel.add(clear);
            frame.add(panel);
            frame.pack();
            frame.setVisible(true);
        });
    }
}
