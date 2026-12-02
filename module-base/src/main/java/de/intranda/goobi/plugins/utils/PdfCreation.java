package de.intranda.goobi.plugins.utils;

import java.io.IOException;
import java.io.OutputStream;
import java.net.URISyntaxException;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.goobi.presentation.contentServlet.controller.GetMetsPdfAction;

import de.unigoettingen.sub.commons.contentlib.exceptions.ContentLibException;
import de.unigoettingen.sub.commons.contentlib.servlet.controller.GetPdfAction;
import de.unigoettingen.sub.commons.contentlib.servlet.model.ContentServerConfiguration;
import de.unigoettingen.sub.commons.contentlib.servlet.model.MetsPdfRequest;
import de.unigoettingen.sub.commons.contentlib.servlet.model.SinglePdfRequest;

/**
 * Creates pdf files directly with the content server library, without a request to the REST api or a servlet of goobi workflow.
 */
public final class PdfCreation {

    /** Parameters of the delivered pdfs: reduced resolution and grayscale */
    public static final Map<String, String> REDUCED_GRAYSCALE = Map.of("resolution", "150", "convertToGrayscale", "true");

    private PdfCreation() {
    }

    /**
     * Write a pdf created from the given (goobi) METS file to the given output stream. The page images are taken from the given folder.
     *
     * @param metsFile the METS file of the process
     * @param imageFolder the folder containing the page images
     * @param parameters additional content server parameters, e.g. {@link #REDUCED_GRAYSCALE}
     * @param out the stream to write the pdf to
     * @throws URISyntaxException
     * @throws ContentLibException
     * @throws IOException
     */
    public static void writePdfFromMets(Path metsFile, Path imageFolder, Map<String, String> parameters, OutputStream out)
            throws URISyntaxException, ContentLibException, IOException {
        MetsPdfRequest pdfRequest = new MetsPdfRequest(metsFile.toUri(), null, true, parameters);
        pdfRequest.setImageSource(imageFolder.toUri());
        new GetMetsPdfAction().writePdf(pdfRequest, ContentServerConfiguration.getInstance(), out);
    }

    /**
     * Write a pdf containing the given images in the given order to the given output stream.
     *
     * @param images the images to include, must not be empty
     * @param parameters additional content server parameters, e.g. {@link #REDUCED_GRAYSCALE}
     * @param out the stream to write the pdf to
     * @throws URISyntaxException
     * @throws ContentLibException
     * @throws IOException
     */
    public static void writePdfFromImages(List<Path> images, Map<String, String> parameters, OutputStream out)
            throws URISyntaxException, ContentLibException, IOException {
        if (images == null || images.isEmpty()) {
            throw new IOException("No images found to create pdf from");
        }
        String imageList = images.stream().map(image -> image.toUri().toString()).collect(Collectors.joining("$"));
        SinglePdfRequest pdfRequest = new SinglePdfRequest(imageList, parameters);
        new GetPdfAction().writePdf(pdfRequest, ContentServerConfiguration.getInstance(), out);
    }
}
