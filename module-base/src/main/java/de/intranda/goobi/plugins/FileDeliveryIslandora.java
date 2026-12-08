package de.intranda.goobi.plugins;

import java.io.File;
import java.io.IOException;
import java.io.OutputStream;
import java.net.URISyntaxException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;

import org.apache.commons.configuration.XMLConfiguration;
import org.apache.commons.io.FileUtils;
import org.goobi.api.mail.SendMail;
import org.goobi.beans.GoobiProperty;
import org.goobi.beans.Process;
import org.goobi.beans.Processproperty;
import org.goobi.beans.Step;
import org.goobi.production.enums.LogType;
import org.goobi.production.enums.PluginGuiType;
import org.goobi.production.enums.PluginType;
import org.goobi.production.enums.StepReturnValue;
import org.goobi.production.plugin.interfaces.IPlugin;
import org.goobi.production.plugin.interfaces.IStepPlugin;

import de.intranda.goobi.plugins.utils.ArchiveUtils;
import de.sub.goobi.config.ConfigPlugins;
import de.sub.goobi.config.ConfigurationHelper;
import de.sub.goobi.helper.Helper;
import de.sub.goobi.helper.NIOFileUtils;
import de.sub.goobi.helper.StorageProvider;
import de.sub.goobi.helper.VariableReplacer;
import de.sub.goobi.helper.exceptions.DAOException;
import de.sub.goobi.media.pdf.PDFGenerator;
import de.sub.goobi.media.pdf.PdfOptions;
import de.sub.goobi.media.pdf.PdfSources;
import de.sub.goobi.persistence.managers.ProcessManager;
import de.unigoettingen.sub.commons.contentlib.exceptions.ContentLibException;
import lombok.extern.log4j.Log4j2;
import net.xeoh.plugins.base.annotations.PluginImplementation;

@Log4j2
@PluginImplementation
public class FileDeliveryIslandora implements IStepPlugin, IPlugin {

    /** Options of the delivered pdfs: reduced resolution and grayscale */
    private static final PdfOptions PDF_OPTIONS = PdfOptions.DEFAULT.withResolution(150).withConvertToGrayscale(true);

    private static final long serialVersionUID = -7680783972841493378L;

    private String pluginname = "FileDeliveryIslandora";
    private Step step;
    private Process process;
    private String returnPath;

    private static final String PROPERTYTITLE = "PDFURL";

    @Override
    public PluginType getType() {
        return PluginType.Step;
    }

    @Override
    public String getTitle() {
        return pluginname;
    }

    public String getDescription() {
        return pluginname;
    }

    @Override
    public void initialize(Step step, String returnPath) {
        this.step = step;
        this.process = step.getProzess();
        this.returnPath = returnPath;
    }

    @Override
    public boolean execute() {
        String mailAddress = "";
        String format = "";
        for (GoobiProperty pe : process.getEigenschaftenList()) {
            if ("email".equalsIgnoreCase(pe.getTitel())) {
                mailAddress = pe.getWert();
            } else if ("format".equalsIgnoreCase(pe.getTitel())) {
                format = pe.getWert();
            }
        }
        if (mailAddress == null || mailAddress.length() == 0) {
            createMessages(Helper.getTranslation(process.getTitel() + ": delivery failed, email address is missing or empty."), null, null);

            return false;
        }

        if (format == null || format.isEmpty()) {
            createMessages(Helper.getTranslation(process.getTitel() + ": delivery failed, format is missing or empty."), null, null);
            return false;
        }

        boolean createPdf = "PDF".equalsIgnoreCase(format);
        String imageFolderConfig = ConfigPlugins.getPluginConfig(this).getString("imageFolder", "{imagepath}/customer_tif");
        Path pdfFile = null;

        if (createPdf) {
            // - Ordner mit den Bildern fuer das PDF ermitteln
            Path imageFolder = resolveFolder("imageFolder", "{imagepath}/customer_tif");
            if (imageFolder == null) {
                return false;
            }

            // - Ordner fuer das PDF ermitteln, per default der Bildordner
            String pdfFolderConfig = ConfigPlugins.getPluginConfig(this).getString("pdfFolder", imageFolderConfig);
            String pdfFolderName = new VariableReplacer(null, null, process, step).replace(pdfFolderConfig);
            if (pdfFolderName == null || pdfFolderName.isBlank()) {
                createMessages(process.getTitel() + ": delivery failed, pdfFolder '" + pdfFolderConfig + "' resolved to an empty path.", null, null);
                return false;
            }
            pdfFile = Path.of(pdfFolderName).resolve(process.getTitel() + ".pdf");

            // - PDF aus allen Bildern und PDFs des Bildordners erzeugen, ohne METS-Datei. Ein bereits vorhandenes PDF wird wiederverwendet
            if (StorageProvider.getInstance().isFileExists(pdfFile)) {
                log.info(process.getTitel() + ": using existing pdf " + pdfFile);
            } else {
                List<Path> images = StorageProvider.getInstance().listFiles(imageFolder.toString(), NIOFileUtils.imageOrPdfNameFilter);
                try {
                    StorageProvider.getInstance().createDirectories(pdfFile.getParent());
                    try (OutputStream fos = Files.newOutputStream(pdfFile)) {
                        PDFGenerator.writePdfFromImages(images, PdfSources.forImageFolder(imageFolder), PDF_OPTIONS, fos);
                    }
                } catch (IOException | URISyntaxException | ContentLibException e) {
                    // kein unvollstaendiges PDF liegen lassen, es wuerde sonst beim naechsten Mal wiederverwendet
                    FileUtils.deleteQuietly(pdfFile.toFile());
                    createMessages(process.getTitel() + ": delivery failed, error creating pdf: " + e.getMessage(), e, null);
                    return false;
                }
            }
        }

        // - zu zippenden Ordner ermitteln. Ohne Konfiguration ist das der Bildordner
        Path zipFolder = resolveFolder("zipFolder", imageFolderConfig);
        if (zipFolder == null) {
            return false;
        }
        List<Path> filenames = new ArrayList<>(StorageProvider.getInstance().listFiles(zipFolder.toString(), NIOFileUtils.DATA_FILTER));
        File filesFolder = zipFolder.toFile();

        // - das PDF zusaetzlich ausliefern. Liegt es im zu zippenden Ordner, ist es bereits enthalten
        if (pdfFile != null) {
            Path pdfFileName = pdfFile.getFileName();
            boolean pdfContained = filenames.stream().anyMatch(file -> file.getFileName().equals(pdfFileName));
            if (!pdfContained) {
                filenames.add(pdfFile);
            } else if (!zipFolder.toAbsolutePath().normalize().equals(pdfFile.getParent().toAbsolutePath().normalize())) {
                log.warn(process.getTitel() + ": zip folder contains a file named " + pdfFileName + ", the pdf in " + pdfFile.getParent()
                        + " is not delivered");
            }
        }

        File compressedFile =
                new File(ConfigurationHelper.getInstance().getTemporaryFolder() + System.currentTimeMillis() + "_" + process.getTitel() + ".zip");
        File destFile =
                new File(ConfigPlugins.getPluginConfig(this).getString("destinationFolder", "/opt/digiverso/pdfexport/"), compressedFile.getName());

        log.debug("Found " + filenames.size() + " files.");

        byte[] origArchiveChecksum = null;
        try {
            origArchiveChecksum = ArchiveUtils.zipFiles(filenames, compressedFile);
        } catch (IOException e) {
            createMessages("Failed to zip files to archive for " + process.getTitel() + ". Aborting.", e, compressedFile);
            return false;
        }

        log.info("Validating zip-archive");
        byte[] origArchiveAfterZipChecksum = null;
        try {
            origArchiveAfterZipChecksum = ArchiveUtils.createChecksum(compressedFile);
        } catch (NoSuchAlgorithmException | IOException e) {
            createMessages("Failed to zip files to archive for " + process.getTitel() + ". Aborting.", e, compressedFile);

            return false;
        }

        if (ArchiveUtils.validateZip(compressedFile, true, filesFolder, filenames.size())) {
            log.info("Zip archive for " + process.getTitel() + " is valid");
        } else {
            createMessages("Failed to zip files to archive for " + process.getTitel() + ". Aborting.", null, compressedFile);
            return false;
        }
        // ////////Done validating archive

        // ////////copying archive file and validating copy
        log.info("Copying zip archive for " + process.getTitel() + " to archive");
        try {
            ArchiveUtils.copyFile(compressedFile, destFile);
            // validation
            if (!MessageDigest.isEqual(origArchiveAfterZipChecksum, ArchiveUtils.createChecksum(destFile))) {
                createMessages(process.getTitel() + ": " + "Error copying archive file to archive: Copy is not valid. Aborting.", null,
                        compressedFile);
                return false;
            }
        } catch (IOException | NoSuchAlgorithmException e) {
            createMessages(process.getTitel() + ": " + "Error validating copied archive. Aborting.", e, compressedFile);
            return false;
        }
        log.info("Zip archive copied to " + destFile.getAbsolutePath() + " and found to be valid.");

        //
        //        // - an anderen Ort kopieren
        //        String destination = ConfigPlugins.getPluginConfig(this).getString("destinationFolder", "/opt/digiverso/pdfexport/");
        String downloadServer = ConfigPlugins.getPluginConfig(this).getString("downloadServer", "http://leiden01.intranda.com/goobi/");
        String downloadUrl = downloadServer + destFile.getName();

        // - Name/Link als Property speichern

        boolean matched = false;
        for (GoobiProperty pe : process.getEigenschaftenList()) {
            if (PROPERTYTITLE.equals(pe.getTitel())) {
                pe.setWert(downloadUrl);
                matched = true;
                break;
            }
        }

        if (!matched) {
            Processproperty pe = new Processproperty();
            pe.setTitel(PROPERTYTITLE);
            pe.setWert(downloadUrl);
            process.getEigenschaften().add(pe);
            pe.setProzess(process);
        }

        try {
            ProcessManager.saveProcess(process);
        } catch (DAOException e) {
            createMessages(process.getTitel() + ": " + Helper.getTranslation("fehlerNichtSpeicherbar"), e, compressedFile);
            return false;
        }

        // - mail versenden
        postMail(mailAddress, downloadUrl);

        if (compressedFile != null && compressedFile.exists()) {
            FileUtils.deleteQuietly(compressedFile);
        }
        return true;
    }

    @Override
    public String cancel() {
        return returnPath;

    }

    @Override
    public String finish() {
        return returnPath;

    }

    @Override
    public HashMap<String, StepReturnValue> validate() {
        return null;
    }

    @Override
    public Step getStep() {
        return null;
    }

    @Override
    public PluginGuiType getPluginGuiType() {
        return PluginGuiType.NONE;
    }

    private void createMessages(String message, Exception e, File tempFile) {
        if (e != null) {
            log.error(message, e);
            Helper.setFehlerMeldung(message, e);
        } else {
            Helper.setFehlerMeldung(message);
            log.error(message);
        }
        Helper.addMessageToProcessJournal(process.getId(), LogType.ERROR, message, "automatic");

        if (tempFile != null && tempFile.exists()) {
            FileUtils.deleteQuietly(tempFile);
        }

    }

    public void postMail(String recipient, String downloadUrl)  {

        @SuppressWarnings("deprecation")
        XMLConfiguration config = ConfigPlugins.getPluginConfig(this);

        String subject = config.getString("MAIL_SUBJECT", "Leiden University – Digitisation Order Special Collections University Library");
        String mailBody = config.getString("MAIL_BODY", "{0}");
        mailBody = mailBody.replace("{0}", downloadUrl);

        VariableReplacer replacer = new VariableReplacer(null, null, process, step);
        mailBody = replacer.replace(mailBody);

        SendMail.getInstance().sendMailToUser(mailBody, subject, recipient);

    }

    @Override
    public String getPagePath() {
        return null;
    }


    /**
     * Resolve the folder configured in the given parameter. Goobi variables like {tifpath}, {origpath} or {folder.xyz} are replaced. The folder
     * must exist and contain images or pdf files, otherwise an error message is created.
     *
     * @param parameter name of the configuration parameter
     * @param defaultValue value to use if the parameter is not configured
     * @return the resolved folder, or null if it does not exist or contains neither images nor pdf files
     */
    private Path resolveFolder(String parameter, String defaultValue) {
        String configured = ConfigPlugins.getPluginConfig(this).getString(parameter, defaultValue);
        String folderName = new VariableReplacer(null, null, process, step).replace(configured);
        if (folderName == null || folderName.isBlank() || !StorageProvider.getInstance().isFileExists(Path.of(folderName))) {
            createMessages(process.getTitel() + ": delivery failed, " + parameter + " '" + configured + "' resolved to '" + folderName
                    + "' does not exist.", null, null);
            return null;
        }
        if (StorageProvider.getInstance().listFiles(folderName, NIOFileUtils.imageOrPdfNameFilter).isEmpty()) {
            createMessages(process.getTitel() + ": delivery failed, " + parameter + " '" + folderName + "' contains no images or pdf files.", null,
                    null);
            return null;
        }
        return Path.of(folderName);
    }

}
