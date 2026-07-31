package fr.sibony.legaldoc.batch;

import org.springframework.batch.item.ExecutionContext;
import org.springframework.batch.item.ItemStreamException;
import org.springframework.batch.item.ItemStreamReader;
import org.springframework.core.io.Resource;

import javax.xml.stream.XMLEventReader;
import javax.xml.stream.XMLEventWriter;
import javax.xml.stream.XMLInputFactory;
import javax.xml.stream.XMLOutputFactory;
import javax.xml.stream.XMLStreamConstants;
import javax.xml.stream.XMLStreamException;
import javax.xml.stream.events.XMLEvent;
import java.io.InputStream;
import java.io.StringWriter;

/**
 * Lit un corpus XML en flux et restitue chaque élément cible sous forme de
 * fragment XML autonome.
 *
 * <p>Pourquoi StAX et pas DOM : un export d'éditeur juridique se compte en
 * centaines de mégaoctets. Charger l'arbre complet en mémoire ferait tomber le
 * conteneur. StAX lit en avançant, l'empreinte reste celle d'un seul document.
 *
 * <p>Le reader implémente {@link ItemStreamReader} et non le simple
 * {@code ItemReader} : Spring Batch peut ainsi ouvrir et fermer proprement le
 * flux autour du step, et le reader est correctement libéré même si le job
 * échoue en cours de route.
 *
 * <p>Ce reader n'est pas <em>restartable</em> au sens strict : en cas de reprise
 * il repart du début du fichier. C'est un choix assumé pour un job idempotent
 * dont l'écriture est protégée par une contrainte d'unicité sur la référence.
 */
public class XmlFragmentItemReader implements ItemStreamReader<String> {

    private final Resource resource;
    private final String targetElement;

    private InputStream inputStream;
    private XMLEventReader eventReader;
    private XMLInputFactory inputFactory;
    private XMLOutputFactory outputFactory;

    public XmlFragmentItemReader(Resource resource, String targetElement) {
        this.resource = resource;
        this.targetElement = targetElement;
    }

    @Override
    public void open(ExecutionContext executionContext) throws ItemStreamException {
        try {
            inputFactory = XMLInputFactory.newInstance();
            // Durcissement : un corpus vient d'un tiers, on refuse les entités
            // externes et les DTD (XXE, milliard de rires).
            inputFactory.setProperty(XMLInputFactory.SUPPORT_DTD, false);
            inputFactory.setProperty(XMLInputFactory.IS_SUPPORTING_EXTERNAL_ENTITIES, false);
            outputFactory = XMLOutputFactory.newInstance();

            inputStream = resource.getInputStream();
            eventReader = inputFactory.createXMLEventReader(inputStream);
        } catch (Exception e) {
            throw new ItemStreamException("Ouverture du corpus impossible : " + resource, e);
        }
    }

    @Override
    public String read() throws XMLStreamException {
        while (eventReader != null && eventReader.hasNext()) {
            XMLEvent event = eventReader.peek();
            if (event.getEventType() == XMLStreamConstants.START_ELEMENT
                    && targetElement.equals(event.asStartElement().getName().getLocalPart())) {
                return serializeCurrentSubtree();
            }
            eventReader.nextEvent();
        }
        return null; // fin du flux, Spring Batch termine le step
    }

    /**
     * Recopie le sous-arbre courant dans une chaîne. Le compteur de profondeur
     * garantit qu'on s'arrête sur la balise fermante correspondante, y compris
     * si l'élément cible est imbriqué dans un homonyme.
     */
    private String serializeCurrentSubtree() throws XMLStreamException {
        StringWriter buffer = new StringWriter();
        XMLEventWriter writer = outputFactory.createXMLEventWriter(buffer);
        int depth = 0;
        try {
            do {
                XMLEvent event = eventReader.nextEvent();
                if (event.isStartElement()) {
                    depth++;
                } else if (event.isEndElement()) {
                    depth--;
                }
                writer.add(event);
            } while (depth > 0 && eventReader.hasNext());
            writer.flush();
        } finally {
            writer.close();
        }
        return buffer.toString();
    }

    @Override
    public void update(ExecutionContext executionContext) {
        // rien à persister : ce reader ne supporte pas la reprise à chaud
    }

    @Override
    public void close() throws ItemStreamException {
        try {
            if (eventReader != null) {
                eventReader.close();
            }
            if (inputStream != null) {
                inputStream.close();
            }
        } catch (Exception e) {
            throw new ItemStreamException("Fermeture du corpus impossible", e);
        } finally {
            eventReader = null;
            inputStream = null;
        }
    }
}
