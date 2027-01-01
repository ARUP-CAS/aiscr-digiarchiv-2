package cz.inovatika.arup.digiarchiv.web4;

import cz.inovatika.arup.digiarchiv.web4.fedora.FedoraUtils;
import cz.inovatika.arup.digiarchiv.web4.imagging.ImageAccess;
import cz.inovatika.arup.digiarchiv.web4.imagging.ImageSupport;
import cz.inovatika.arup.digiarchiv.web4.index.SolrSearcher;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.logging.Level;
import java.util.logging.Logger;
import javax.imageio.ImageIO;
import jakarta.servlet.ServletContext;
import jakarta.servlet.ServletException;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.PrintWriter;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import org.apache.commons.io.FileUtils;
import org.apache.commons.io.IOUtils;
import org.apache.commons.text.StringEscapeUtils;
import org.apache.solr.client.solrj.SolrClient;
import org.apache.solr.client.solrj.request.SolrQuery;
import org.apache.solr.client.solrj.jetty.HttpJettySolrClient;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 *
 * @author alberto
 */
@WebServlet(name = "ImageServlet", urlPatterns = {"/img/*"})
public class ImageServlet extends HttpServlet {

    public static final Logger LOGGER = Logger.getLogger(ImageServlet.class.getName());

    /**
     * Processes requests for both HTTP <code>GET</code> and <code>POST</code>
     * methods.
     *
     * @param request servlet request
     * @param response servlet response
     * @throws ServletException if a servlet-specific error occurs
     * @throws IOException if an I/O error occurs
     */
    protected void processRequest(HttpServletRequest request, HttpServletResponse response)
            throws ServletException, IOException {

        try {
            String action = request
                    .getPathInfo();
            if (action != null) {
                action = action.substring(1);
                Actions actionToDo = Actions.valueOf(action.toUpperCase());
                actionToDo.doPerform(request, response, getServletContext());
            } else {
                response.getWriter().print("action -> " + StringEscapeUtils.escapeHtml4(action));
            }
        } catch (IOException e1) {
            LOGGER.log(Level.SEVERE, e1.getMessage(), e1);
            response.setStatus(HttpServletResponse.SC_INTERNAL_SERVER_ERROR);
            response.sendError(HttpServletResponse.SC_INTERNAL_SERVER_ERROR, e1.toString());
            response.getWriter().print(e1.toString());
        } catch (SecurityException e1) {
            LOGGER.log(Level.SEVERE, e1.getMessage(), e1);
            response.setStatus(HttpServletResponse.SC_FORBIDDEN);
        } catch (Exception e1) {
            LOGGER.log(Level.SEVERE, e1.getMessage(), e1);
            response.setStatus(HttpServletResponse.SC_INTERNAL_SERVER_ERROR);
            response.sendError(HttpServletResponse.SC_INTERNAL_SERVER_ERROR, e1.toString());
            response.getWriter().print(e1.toString());
        }
    }

    /**
     * Sestavi hlavicku Content-Disposition podle RFC 6266. Parametr filename
     * obsahuje jen bezpecne znaky ASCII, uplny nazev je ve filename* (RFC 5987).
     *
     * @param filename nazev souboru
     * @return hodnota hlavicky
     */
    private static String contentDisposition(String filename) {
        String ascii = filename.replaceAll("[^\\x20-\\x7E]|[\"\\\\%]", "_");
        String encoded = URLEncoder.encode(filename, StandardCharsets.UTF_8).replace("+", "%20").replace("*", "%2A");
        return "inline; filename=\"" + ascii + "\"; filename*=UTF-8''" + encoded;
    }

    private static BufferedImage logoImg(OutputStream out, ServletContext ctx) throws IOException {
        String empty = ctx.getRealPath(File.separator) + "/assets/img/logo-watermark-white.png";
        return ImageIO.read(new File(empty));

    }

    private static void emptyImg(HttpServletResponse response, ServletContext ctx) throws IOException {
        String empty = ctx.getRealPath(File.separator) + "/assets/img/empty.png";
        response.setContentType("image/png");
        BufferedImage bi = ImageIO.read(new File(empty));
         
        ImageIO.write(bi, "png", response.getOutputStream());
    }

    private static JSONObject getDocument(String id) throws Exception {
        try (SolrClient solr = new HttpJettySolrClient.Builder(Options.getInstance().getString("solrhost")).build()) {
            SolrQuery query = new SolrQuery("*") 
                    .addSort("datestamp", SolrQuery.ORDER.desc)
                    .setFields("entity,soubor:[json]")
                    .addFilterQuery("soubor_id:\"" + id + "\"")
                    .addFilterQuery("searchable:true");

            JSONObject json = SolrSearcher.json(solr, "entities", query);
            if (json.getJSONObject("response").getJSONArray("docs").length() == 0) {
                LOGGER.log(Level.WARNING, "{0} not found", id);
                return null;
            }
            JSONArray soubor = json.getJSONObject("response").getJSONArray("docs").getJSONObject(0).getJSONArray("soubor");
            String entity = json.getJSONObject("response").getJSONArray("docs").getJSONObject(0).getString("entity");
            for (int i = 0; i< soubor.length(); i++) {
                JSONObject doc = soubor.getJSONObject(i);
                if (id.equals(doc.optString("id"))) {
                    doc.put("entity", entity);
                    return doc;
                }
            }
        } catch (Exception ex) {
            return null;
        }
        return null;
    }

    private static void writeImg(HttpServletResponse response, String id, String imgSize, String dist, ServletContext ctx) throws Exception {

        SolrQuery query = new SolrQuery();
        query.setQuery("id:\"" + id + "\"");

        JSONObject doc = getDocument(id);
        if (doc == null) {
            emptyImg(response, ctx);
            return;
        }

        // String mime = doc.optString("mimetype", "image/jpeg");
        
        String mime = "image/png";
        String url = doc.getString("path") + "/" + imgSize;
        if (url.contains("record")) {
            url = url.substring(url.indexOf("record"));
        }
        
        
        
        InputStream is = FedoraUtils.requestInputStream(url); 

        if (is != null) {
            // String mime = getServletContext().getMimeType(f.getName());
            response.setContentType(mime);

            response.setHeader("Content-Disposition", contentDisposition(id));

            // BufferedImage bi = ImageIO.read(f);
            BufferedImage bi = ImageIO.read(is);
            if (bi != null) {
                ImageSupport.addWatermark(bi, logoImg(response.getOutputStream(), ctx), (float) Options.getInstance().getDouble("watermark.alpha", 0.2f));
                ImageIO.write(bi, mime.split("/")[1], response.getOutputStream());
            } else {
                LOGGER.log(Level.FINE, "Response is not image {0}. ", id);
                emptyImg(response, ctx);
            }
            is.close();   

        } else {
            //LOG to file
            //File file = new File(Options.getInstance().getString("thumbsDir") + File.separator + "missed.txt");
            //FileUtils.writeStringToFile(file, id + System.getProperty("line.separator"), "UTF-8", true);
            //LOGGER.log(Level.WARNING, "{0} not found", id);
            emptyImg(response, ctx);
        }
    }

    enum Actions {

        THUMB {
            @Override
            void doPerform(HttpServletRequest request, HttpServletResponse response, ServletContext ctx) throws Exception {
                String id = request.getParameter("id");
                if (id != null && !id.equals("")) {
                    try {
                        writeImg(response, id, "thumb", request.getParameter("dist"), ctx);
                    } catch (Exception ex) {
                        LOGGER.log(Level.SEVERE, "Error getting thumb from fedora"); 
                        LOGGER.log(Level.SEVERE, "", ex);    
                        emptyImg(response, ctx);
                    }
                } else {
                    LOGGER.info("no id");
                    emptyImg(response, ctx);
                }

            }
        },
        MEDIUM {
            @Override
            void doPerform(HttpServletRequest request, HttpServletResponse response, ServletContext ctx) throws Exception {
                if (!ImageAccess.isAllowed(request, true)) {
                    response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
                    int code = HttpServletResponse.SC_FORBIDDEN;
                    
                    String msg = Options.getInstance().getJSONObject("Handle").optString("msg", "not_found");
                    String cs = I18n.getInstance().getLocale("cs").getJSONObject("dialog").getJSONObject("alert").optString("document_" + code);
                    String en = I18n.getInstance().getLocale("en").getJSONObject("dialog").getJSONObject("alert").optString("document_" + code);
                    msg = msg.replaceAll("###code###", code + "").replaceAll("###code_txt_cs###", cs).replaceAll("###code_txt_en###", en);
                    response.setContentType("text/html;charset=UTF-8");
                    PrintWriter writer = response.getWriter();
                    writer.print("<html><head><meta charset=\"utf-8\"></head><body>");
                    writer.print(msg);
                    writer.print("</body></html>");
          
                    //response.getWriter().println("insuficient rights!!");
                    return;
                }
                String id = request.getParameter("id"); 
                if (id != null && !id.equals("")) {
                    try {
                        writeImg(response, id, "thumb-large", request.getParameter("dist"), ctx);
                    } catch (Exception ex) {
                        LOGGER.log(Level.SEVERE, "", ex);
                        emptyImg(response, ctx);
                    }
                } else {
                    LOGGER.info("no id");
                    emptyImg(response, ctx);
                }

            }
        },
        FULL {
            @Override
            void doPerform(HttpServletRequest request, HttpServletResponse response, ServletContext ctx) throws Exception {
              
              String id = request.getParameter("id");
              
              //rate-limit
              String ip = request.getRemoteAddr();
              long retryTime = AppState.canGetFileInterval(ip, id); //miliseconds
              if (retryTime > 0) {
                response.setStatus(429); // 429 Too Many Requests
                response.addHeader("Retry-After", (int)Math.ceil(retryTime*.001) + "");
                response.getWriter().print("Try in " + (int)Math.ceil(retryTime*.001) + " seconds.");
                return;
              } else if (retryTime == -1) {
                response.setStatus(429); // 429 Too Many Requests
                response.getWriter().print("Downloading file still in progress. Try later.");
                return;
              }
        
                if (!ImageAccess.isAllowed(request, true)) {
                    response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
                    response.getWriter().println("insuficient rights!!");
                    return;
                }
                String dist = request.getParameter("dist");
                boolean distExists = false;
                if (id != null && !id.equals("")) {
                    File f = null;
                    try {

                        JSONObject doc = getDocument(id);
                        if (doc == null) {
                            return;
                        }

                        String mime = doc.getString("mimetype");
                        String filename = doc.getString("nazev");
                        JSONArray distribuce = doc.getJSONArray("distribuce");
                        for (int i =0 ; i< distribuce.length(); i++) {
                          JSONObject d = distribuce.getJSONObject(i);
                          if (dist != null && dist.equals(d.optString("path"))) {
                            mime = d.optString("mimetype");
                            filename = d.optString("filename");
                            distExists = true;
                          }
                        }
                        if (!distExists) {
                            response.setStatus(HttpServletResponse.SC_NOT_FOUND);
                            response.getWriter().println("Distribuce not found");
                            return;
                        }
                        if (mime != null) {
                            response.setContentType(mime);
                        } else {
                            response.setContentType("image/jpeg");
                        }
                        response.setHeader("Content-Disposition", contentDisposition(filename));
                        
                        String url = doc.getString("path") + "/" + dist;
                        if ( url.contains("record")) {
                            url = url.substring(url.indexOf("record"));
                        }
                        
                        // Nazev docasneho souboru nesmi obsahovat vstup z pozadavku
                        f = File.createTempFile("img-", "-orig", new File(InitServlet.TEMP_DIR));
                        try (InputStream is = FedoraUtils.requestInputStream(url)) {
                            FileUtils.copyInputStreamToFile(is, f);
                        }
                        LOGGER.log(Level.FINE, "bytes received: {0}", f.length());
                        try (InputStream fis = new FileInputStream(f)) {
                            IOUtils.copy(fis, response.getOutputStream());
                        }
                        // InputStream is = getFromFedora(id, "orig");
                        // IOUtils.copy(is, response.getOutputStream());
                        LogAnalytics.log(request, doc.getString("path"), "file", doc.getString("entity"));

                    } catch (Exception ex) {
                        LOGGER.log(Level.SEVERE, "", ex);
                        emptyImg(response, ctx);
                    } finally {
                        if (f != null) {
                            f.delete();
                        }
                    }
                } else {
                    LOGGER.info("no id");
                    emptyImg(response, ctx);
                }

            }
        };

        abstract void doPerform(HttpServletRequest req, HttpServletResponse resp, ServletContext ctx) throws Exception;
    }

    // <editor-fold defaultstate="collapsed" desc="HttpServlet methods. Click on the + sign on the left to edit the code.">
    /**
     * Handles the HTTP <code>GET</code> method.
     *
     * @param request servlet request
     * @param response servlet response
     * @throws ServletException if a servlet-specific error occurs
     * @throws IOException if an I/O error occurs
     */
    @Override
    protected void doGet(HttpServletRequest request, HttpServletResponse response)
            throws ServletException, IOException {
        processRequest(request, response);
    }

    /**
     * Handles the HTTP <code>POST</code> method.
     *
     * @param request servlet request
     * @param response servlet response
     * @throws ServletException if a servlet-specific error occurs
     * @throws IOException if an I/O error occurs
     */
    @Override
    protected void doPost(HttpServletRequest request, HttpServletResponse response)
            throws ServletException, IOException {
        processRequest(request, response);
    }

    /**
     * Returns a short description of the servlet.
     *
     * @return a String containing servlet description
     */
    @Override
    public String getServletInfo() {
        return "Short description";
    }// </editor-fold>

}
