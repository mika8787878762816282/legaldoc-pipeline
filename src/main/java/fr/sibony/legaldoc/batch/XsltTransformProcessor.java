package fr.sibony.legaldoc.batch;

import net.sf.saxon.TransformerFactoryImpl;
import org.springframework.batch.item.ItemProcessor;
import org.springframework.core.io.Resource;

import javax.xml.transform.Templates;
import javax.xml.transform.Transformer;
import javax.xml.transform.TransformerException;
import javax.xml.transform.TransformerFactory;
import javax.xml.transform.stream.StreamResult;
import javax.xml.transform.stream.StreamSource;
import java.io.InputStream;
import java.io.StringReader;
import java.io.StringWriter;

/**
 * Applique la feuille XSLT 3.0 qui traduit le format source vers la forme pivot.
 *
 * <p>Point de performance : la feuille est compilée une seule fois en
 * {@link Templates} au démarrage. {@code Templates} est thread-safe et
 * réutilisable, {@link Transformer} ne l'est pas. On recrée donc un
 * {@code Transformer} par item, ce qui est peu coûteux, mais jamais la
 * compilation, qui l'est beaucoup.
 */
public class XsltTransformProcessor implements ItemProcessor<String, String> {

    private final Templates templates;

    public XsltTransformProcessor(Resource stylesheet) throws TransformerException {
        // Saxon explicitement, pas la fabrique par défaut du JDK qui ne connaît
        // que XSLT 1.0 et échouerait silencieusement sur xsl:mode ou xsl:function.
        TransformerFactory factory = new TransformerFactoryImpl();
        try (InputStream in = stylesheet.getInputStream()) {
            this.templates = factory.newTemplates(new StreamSource(in));
        } catch (TransformerException e) {
            throw e;
        } catch (Exception e) {
            throw new IllegalStateException("Feuille XSLT illisible : " + stylesheet, e);
        }
    }

    @Override
    public String process(String rawXml) throws TransformerException {
        if (rawXml == null || rawXml.isBlank()) {
            return null; // un item nul est filtré par Spring Batch, pas écrit
        }
        Transformer transformer = templates.newTransformer();
        StringWriter out = new StringWriter();
        transformer.transform(new StreamSource(new StringReader(rawXml)), new StreamResult(out));
        return out.toString();
    }
}
