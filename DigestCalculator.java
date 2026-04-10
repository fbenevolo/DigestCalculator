// NOME E MATRICULA:
// Felipe ... - ...
// Felipe de Aragao Falcao - 2120360

import java.io.File;
import java.nio.file.Files;
import java.security.*;

// PARA XML
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.parsers.DocumentBuilder;
import org.w3c.dom.Document;
import org.w3c.dom.NodeList;
import org.w3c.dom.Node;
import org.w3c.dom.Element;

// PARA ESTRUTURA DE DADOS
import java.util.ArrayList;
import java.util.List;
import java.util.HashMap;
import java.util.Map;

class DigestCalculator {
    public static void main(String[] args) throws NoSuchAlgorithmException {
        if (args.length < 3) {
            System.out.println("Uso: java DigestCalculator <Tipo_Digest> <Caminho_Pasta> <Caminho_ArqListaDigest>");
            System.out.println("Exemplo: java DigestCalculator \"SHA256\" \"Arquivos/\" \"ArqListaDigest.xml\"");
            System.exit(1);
        }

        // Linha de comando
        String digestType = args[0];
        String pathToFiles = args[1];
        String pathToDigestList = args[2];

        // Se a pasta e arquivo XML existem fisicamente
        File filesFolder = new File(pathToFiles);
        if (!filesFolder.exists()) System.exit(1);
        File digestList = new File(pathToDigestList);
        if (!digestList.exists()) System.exit(1);
        
        // Tabela Hash que guardara { "nome_arquivo" : "digest_hex" } lidos do XML
        Map<String, String> knownFilesMap = new HashMap<>();

        // Para guardar os novos registros (NOT FOUND) no XML para em uma proxima execucao dar OK
        List<ElementInfo> filesToSave = new ArrayList<>();

        // Guarda { digestHex : nomeArquivo } para detectar colisoes entre arquivos da pasta pois se tiver dois arquivos diferentes dentro de Arquivos
        // que geram o mesmo Hash, o segundo tambem tem que ser marcado como COLISION, mesmo que esse Hash ainda nao esteja no XML
        Map<String, String> currentSessionDigests = new HashMap<>();

        try {
            if (digestList.exists() && digestList.length() > 0) {
                // Prepara a leitura do arquivo XML
                DocumentBuilderFactory dbFactory = DocumentBuilderFactory.newInstance();
                DocumentBuilder dBuilder = dbFactory.newDocumentBuilder();
                Document doc = dBuilder.parse(digestList); // Carrega o XML
                
                // Normaliza a estrutura do XML
                doc.getDocumentElement().normalize();

                // Remove espacos em branco vazios que podem atrapalhar a identacao
                removeEmptyNodes(doc);

                // Pega todos os blocos <FILE_ENTRY>
                NodeList nList = doc.getElementsByTagName("FILE_ENTRY");

                for (int i = 0; i < nList.getLength(); i++) {
                    Node nNode = nList.item(i);

                    if (nNode.getNodeType() == Node.ELEMENT_NODE) {
                        Element eElement = (Element) nNode;
                        String fileName = eElement.getElementsByTagName("FILE_NAME").item(0).getTextContent();
                        
                        // Pega todos os <DIGEST_ENTRY> que existem para este arquivo
                        NodeList digestEntries = eElement.getElementsByTagName("DIGEST_ENTRY");
                        
                        for (int j = 0; j < digestEntries.getLength(); j++) {
                            Element dElement = (Element) digestEntries.item(j);
                            String typeInXml = dElement.getElementsByTagName("DIGEST_TYPE").item(0).getTextContent();
                            
                            // So guarda no Mapa se o tipo no XML for igual ao que o usuario pediu
                            if (typeInXml.equalsIgnoreCase(digestType)) {
                                String hexInXml = dElement.getElementsByTagName("DIGEST_HEX").item(0).getTextContent();
                                knownFilesMap.put(fileName, hexInXml);
                                break;
                            }
                        }
                    }
                }
            }
        } catch (Exception e) { } // Se o ArqListaDigest.xml estiver vazio, o mapa ficara vazio pois e um comportamento OK para o inicio da execucao

        // JCA exige hifen em SHA-256, mas o PDF pede SHA256 no input
        String algorithm = digestType;
        if (digestType.equals("SHA256")) algorithm = "SHA-256";
        if (digestType.equals("SHA512")) algorithm = "SHA-512";
        if (digestType.equals("SHA1"))   algorithm = "SHA-1";

        // Garante que o usuario escolheu um algoritmo permitido
        List<String> knownDigests = new ArrayList<String>();
        knownDigests.add("MD5");
        knownDigests.add("SHA1");
        knownDigests.add("SHA256");
        knownDigests.add("SHA512");
        if (!knownDigests.contains(digestType)) {
            System.err.println("Digest invalido!");
            System.exit(1);
        }

        // Motor de calculo de Hash (MessageDigest) com o algoritmo escolhido
        MessageDigest messageDigest = MessageDigest.getInstance(algorithm);

        // Processa cada arquivo dentro da pasta fornecida
        for (File file : filesFolder.listFiles()) {
            try {
                // Le os bytes do arquivo
                byte[] fileContentBytes = Files.readAllBytes(file.toPath());
                
                // Atualiza o motor com os bytes e gera o digest
                messageDigest.update(fileContentBytes);
                byte[] digest = messageDigest.digest();
                
                // Converte o array de bytes em String Hexadecimal
                String digestHex = bytesToHex(digest);
                
                // Controle do status
                String status = "";
                String expectedDigest = knownFilesMap.get(file.getName()); // Busca no banco XML

                // Se este hash ja apareceu no XML (com outro nome) ou se ja apareceu nesta rodada (em outro arquivo da pasta)
                String collisionInXml = null;
                for (Map.Entry<String, String> entry : knownFilesMap.entrySet()) {
                    if (entry.getValue().equals(digestHex) && !entry.getKey().equals(file.getName())) {
                        collisionInXml = entry.getKey();
                        break;
                    }
                }

                String collisionInSession = currentSessionDigests.get(digestHex);

                // Status
                if (collisionInXml != null || collisionInSession != null) { status = "COLISION";} // Digest calculado existe no XML, mas para um arquivo com nome diferente ou se o digest ja foi calculado para outro arquivo nesta mesma execucao
                else if (expectedDigest == null) { // Nome do arquivo nao ta no XML
                    status = "NOT FOUND";
                    filesToSave.add(new ElementInfo(file.getName(), digestType, digestHex));
                }
                else if (expectedDigest.equals(digestHex)) { status = "OK"; } // Existe no XML e digest igual
                else { status = "NOT OK"; } // Existe no XML mas digest diferente

                // Registra o digest da rodada para checar contra os proximos arquivos da pasta
                if (collisionInSession == null) { currentSessionDigests.put(digestHex, file.getName()); }

                System.out.println(file.getName() + " " + digestType + " " + digestHex + " " + status);

            } catch (Exception e) {
                System.err.println("Erro ao ler: " + file.getName());
                continue;
            }
        }

        // Se teve pelo menos 1 status NOT FOUND
        if (!filesToSave.isEmpty()) {
            try {
                // Reabre o documento para edicao
                DocumentBuilderFactory dbFactory = DocumentBuilderFactory.newInstance();
                DocumentBuilder dBuilder = dbFactory.newDocumentBuilder();
                Document doc;

                if (digestList.length() == 0) {
                    // Cria um novo documento e a tag raiz
                    doc = dBuilder.newDocument();
                    Element rootElement = doc.createElement("CATALOG"); // Cria <CATALOG>
                    doc.appendChild(rootElement); // Add tag <CATALOG> na raiz
                } // Abre o que ja tem
                else { doc = dBuilder.parse(digestList); }

                Element root = (Element) doc.getElementsByTagName("CATALOG").item(0); // Pega a tag <CATALOG>

                for (ElementInfo info : filesToSave) {
                    Element existingFileEntry = null;

                    // Tenta achar se ja existe um <FILE_ENTRY> com esse nome no XML
                    NodeList currentEntries = doc.getElementsByTagName("FILE_ENTRY");
                    for (int j = 0; j < currentEntries.getLength(); j++) {
                        Element entry = (Element) currentEntries.item(j);
                        String name = entry.getElementsByTagName("FILE_NAME").item(0).getTextContent();
                        if (name.equals(info.name)) {
                            existingFileEntry = entry;
                            break;
                        }
                    }

                    Element fileEntry;
                    if (existingFileEntry != null) { fileEntry = existingFileEntry; } // Usa ele
                    else { // Cria um novo
                        fileEntry = doc.createElement("FILE_ENTRY"); // Cria <FILE_ENTRY>
                        Element fileName = doc.createElement("FILE_NAME"); // Cria <FILE_NAME>
                        fileName.appendChild(doc.createTextNode(info.name)); // Add nome do arquivo entre tags de <FILE_NAME>
                        fileEntry.appendChild(fileName); // Add tag <FILE_NAME> em <FILE_ENTRY>
                        root.appendChild(fileEntry); // Add tag <FILE_ENTRY> em <CATALOG>
                    }
                    
                    Element digestEntry = doc.createElement("DIGEST_ENTRY"); // Cria <DIGEST_ENTRY>
                    
                    Element dType = doc.createElement("DIGEST_TYPE"); // Cria <DIGEST_TYPE>
                    dType.appendChild(doc.createTextNode(info.type)); // Add tipo do digest entre tags de <DIGEST_TYPE>
                    digestEntry.appendChild(dType); // Add tag <DIGEST_TYPE> em <DIGEST_ENTRY>

                    Element dHex = doc.createElement("DIGEST_HEX"); // Cria <DIGEST_HEX>
                    dHex.appendChild(doc.createTextNode(info.hex)); // Add hexadecimal entre tags de <DIGEST_HEX>
                    digestEntry.appendChild(dHex); // Add tag <DIGEST_HEX> em <DIGEST_ENTRY>

                    fileEntry.appendChild(digestEntry); // Add tag <DIGEST_ENTRY> em <FILE_ENTRY>
                }

                removeEmptyNodes(doc);

                // Fabrica de transformacao
                javax.xml.transform.TransformerFactory transformerFactory = javax.xml.transform.TransformerFactory.newInstance();

                // Transformer a partir da fabrica
                javax.xml.transform.Transformer transformer = transformerFactory.newTransformer();

                // Configuracoes para deixar o XML formatado e nao com tudo na mesma linha
                transformer.setOutputProperty(javax.xml.transform.OutputKeys.INDENT, "yes"); // Ativa indentacao
                transformer.setOutputProperty("{http://xml.apache.org/xslt}indent-amount", "4"); // Define 4 espacos
                transformer.setOutputProperty(javax.xml.transform.OutputKeys.OMIT_XML_DECLARATION, "no"); // Mantem o cabecalho <?xml...?>

                // Define a fonte (memoria) e o destino (arquivo no disco)
                javax.xml.transform.dom.DOMSource source = new javax.xml.transform.dom.DOMSource(doc);
                javax.xml.transform.stream.StreamResult result = new javax.xml.transform.stream.StreamResult(digestList);

                // Executa a transformacao
                transformer.transform(source, result);

            } catch (Exception e) {
                System.err.println("Erro ao atualizar o arquivo XML.");
            }
        }
    }

    private static String bytesToHex(byte[] hash) {
        // StringBuilder e tipo um buffer dinamico que e mais eficiente que concatenar Strings com +
        // (2 * hash.length) porque cada byte gera 2 caracteres hexadecimais
        StringBuilder hexString = new StringBuilder(2 * hash.length);
        
        for (int i = 0; i < hash.length; i++) {
            // 0xff & hash[i] garante que o byte seja tratado como positivo
            String hex = Integer.toHexString(0xff & hash[i]);
            
            // Se o hex for apenas 1 digito 'a' faz padding e vira '0a'
            if (hex.length() == 1) { hexString.append('0'); }
            hexString.append(hex);
        }

        return hexString.toString(); // buffer em String
    }

    // Limpa o documento removendo espacos/quebras de linha da estrutura do XML para que o Transformer consiga aplicar a indentacao
    private static void removeEmptyNodes(Node node) {
        NodeList list = node.getChildNodes();
        for (int i = 0; i < list.getLength(); i++) {
            Node child = list.item(i);
            
            // Se for um no de texto e estiver vazio (ou so com espacos/tabs/newlines)
            if (child.getNodeType() == Node.TEXT_NODE && child.getTextContent().trim().isEmpty()) {
                node.removeChild(child);
                i--;
            } // Se o no tiver filhos, chama recursivamente para limpar os niveis abaixo
            else if (child.hasChildNodes()) { removeEmptyNodes(child); }
        }
    }
}

class ElementInfo {
    String name;
    String type;
    String hex;

    ElementInfo(String name, String type, String hex) {
        this.name = name;
        this.type = type;
        this.hex = hex;
    }
}