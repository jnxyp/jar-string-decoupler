package net.jnxyp.jarstringdecoupler;

import net.jnxyp.jarstringdecoupler.cli.Options;
import net.jnxyp.jarstringdecoupler.jar.JarProcessor;
import net.jnxyp.jarstringdecoupler.report.JsonReportWriter;
import net.jnxyp.jarstringdecoupler.report.RewriteReport;

import java.io.IOException;

public final class Main {
    private Main() {
    }

    public static void main(String[] args) {
        try {
            Options options = Options.parse(args);
            if (options.help()) {
                Options.printUsage(System.out);
                return;
            }

            RewriteReport report = new JarProcessor().process(options);
            if (options.report() != null) {
                new JsonReportWriter().write(report, options.report());
            }
            if (!options.quiet()) {
                System.out.println(report.shortSummary());
            }
        } catch (IllegalArgumentException e) {
            System.err.println("error: " + e.getMessage());
            System.err.println();
            Options.printUsage(System.err);
            System.exit(2);
        } catch (UnsupportedOperationException e) {
            System.err.println("error: " + e.getMessage());
            System.exit(3);
        } catch (IOException e) {
            System.err.println("error: " + e.getMessage());
            System.exit(1);
        }
    }
}
