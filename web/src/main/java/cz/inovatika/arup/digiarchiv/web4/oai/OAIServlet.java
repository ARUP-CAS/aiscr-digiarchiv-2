package cz.inovatika.arup.digiarchiv.web4.oai;

import cz.inovatika.arup.digiarchiv.web4.AuthService;
import cz.inovatika.arup.digiarchiv.web4.Options;
import java.io.IOException;
import java.io.PrintWriter;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.logging.Level;
import java.util.logging.Logger;
import jakarta.servlet.ServletException;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 *
 * @author alberto
 */
@WebServlet(name = "OAIServlet", urlPatterns = {"/oai/*"})
public class OAIServlet extends HttpServlet {

  public static final Logger LOGGER = Logger.getLogger(OAIServlet.class.getName());

  /**
   * Převede cestu požadavku na podporovanou verzi rozhraní. Podporované verze
   * určuje nastavení <code>OAI.supportedVersions</code>. Vrací hodnotu z
   * nastavení, nikdy text z požadavku, takže ji lze bezpečně vložit do odpovědi.
   *
   * @param pathInfo cesta za <code>/oai</code>, např. <code>/2.2</code>, <code>/v2.2</code> nebo <code>/v2</code>
   * @return podporovaná verze, nebo <code>null</code>, pokud cesta žádné neodpovídá
   */
  private static String resolveVersion(String pathInfo) {
    String requested = "/v2".equals(pathInfo) ? "2.0" : pathInfo.replace("/", "").replace("v", "");
    JSONArray supportedVersions = Options.getInstance().getJSONObject("OAI").getJSONArray("supportedVersions");
    for (int i = 0; i < supportedVersions.length(); i++) {
      String supported = supportedVersions.getString(i);
      if (supported.equals(requested)) {
        return supported;
      }
    }
    return null;
  }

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
    String pathInfo = request.getPathInfo();
    if (pathInfo == null) {
      String currentVersion = Options.getInstance().getJSONObject("OAI").getString("currentVersion");
      if (resolveVersion("/" + currentVersion) == null) {
        LOGGER.log(Level.SEVERE, "OAI.currentVersion {0} neni v OAI.supportedVersions", currentVersion);
        response.sendError(HttpServletResponse.SC_INTERNAL_SERVER_ERROR);
        return;
      }
      String url = "/" + currentVersion + request.getRequestURI();
      if (request.getQueryString() != null) {
        url += "?" + request.getQueryString();
      }
      response.sendRedirect(url);
      return;
    }
    String version = resolveVersion(pathInfo);
    if (version == null) {
      response.sendError(HttpServletResponse.SC_NOT_FOUND);
      return;
    }
    try {
      String actionNameParam = request.getParameter("verb");
      if (actionNameParam != null) {
        Actions actionToDo = Actions.valueOf(actionNameParam);
        final String authorization = request.getHeader("Authorization");
        if (authorization != null && authorization.toLowerCase().startsWith("basic")) {
          // Authorization: Basic base64credentials
          String base64Credentials = authorization.substring("Basic".length()).trim();
          // credentials = username:password
          String[] values;
          try {
            values = new String(Base64.getDecoder().decode(base64Credentials), StandardCharsets.UTF_8).split(":", 2);
          } catch (IllegalArgumentException ex) {
            values = new String[0];
          }
          JSONObject jo = values.length == 2
                  ? AuthService.login(values[0], values[1])
                  : new JSONObject().put("error", "malformed credentials");
          if (!jo.has("error")) {
            // Nove ID session po prihlaseni (ochrana proti session fixation), stejne jako v LoginServlet
            request.getSession();
            request.changeSessionId();
            request.getSession().setAttribute("user", jo);
          } else {
            response.setContentType("text/xml;charset=UTF-8");
            PrintWriter out = response.getWriter();
            response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
            out.print("Invalid credentials");
            return;
          }

        }
        String xml = actionToDo.doPerform(request, response, version);
        String ua = request.getHeader("User-Agent");
        if (ua != null && (ua.contains("Chrome") || ua.contains("Chromium"))) {
          xml = xml.replace("<?xml-stylesheet type=\"text/xsl\" href=\"/oai2.xsl\" ?>\n", "");
//                  TransformerFactory factory = TransformerFactory.newInstance();
//                  Source xslt = new StreamSource(Options.getInstance().getBrowserXslt());
//                  Source text = new SAXSource(new InputSource(new StringReader(xml)));
//                  Transformer oai2 = factory.newTransformer(xslt);
//                  StringWriter sw = new StringWriter();
//                  oai2.transform(text, new StreamResult(sw));
//                  response.setContentType("text/html;charset=UTF-8");
//                  PrintWriter out = response.getWriter();
//                  out.println(sw.toString());
        }
        response.setContentType("text/xml;charset=UTF-8");
        PrintWriter out = response.getWriter();
        out.println(xml);

      } else {
        OAIRequest oai = new OAIRequest();
        String xml = oai.headerOAI() + oai.responseDateTag()
                + "<request>" + Options.getInstance().getJSONObject("OAI").getString("baseUrl") + "/" + version + "/oai</request>"
                + "<error code=\"badVerb\">verb is absent</error>"
                + "</OAI-PMH>";
        response.setContentType("text/xml;charset=UTF-8");
        PrintWriter out = response.getWriter();
        out.print(xml);
      }
    } catch (IllegalArgumentException e1) {
      LOGGER.log(Level.SEVERE, e1.getMessage(), e1);
      OAIRequest oai = new OAIRequest();
      String xml = oai.headerOAI() + oai.responseDateTag()
              + "<request>" + Options.getInstance().getJSONObject("OAI").getString("baseUrl") + "</request>"
              + "<error code=\"badVerb\">Illegal OAI verb</error>"
              + "</OAI-PMH>";
      response.setContentType("text/xml;charset=UTF-8");
      PrintWriter out = response.getWriter();
      out.print(xml);
    } catch (SecurityException e1) {
      LOGGER.log(Level.SEVERE, e1.getMessage(), e1);
      response.setStatus(HttpServletResponse.SC_FORBIDDEN);
    } catch (Exception e1) {
      LOGGER.log(Level.SEVERE, e1.getMessage(), e1);
      response.setStatus(HttpServletResponse.SC_INTERNAL_SERVER_ERROR);
      response.sendError(HttpServletResponse.SC_INTERNAL_SERVER_ERROR, "Internal server error");
      response.setContentType("text/xml;charset=UTF-8");
      PrintWriter out = response.getWriter();
      out.print(e1.toString());
    }
  }

  enum Actions {
    Identify {
      @Override
      String doPerform(HttpServletRequest req, HttpServletResponse response, String version) throws Exception {
        OAIRequest oai = new OAIRequest();
        return oai.identify(req, version == null ? "2.2" : version);
      }
    },
    ListSets {
      @Override
      String doPerform(HttpServletRequest req, HttpServletResponse response, String version) throws Exception {
        OAIRequest oai = new OAIRequest();
        return oai.listSets(req, version);
      }
    },
    ListMetadataFormats {
      @Override
      String doPerform(HttpServletRequest req, HttpServletResponse response, String version) throws Exception {
        OAIRequest oai = new OAIRequest();
        return oai.metadataFormats(req, version == null ? "2.2" : version);
      }
    },
    GetRecord {
      @Override
      String doPerform(HttpServletRequest req, HttpServletResponse response, String version) throws Exception {
        OAIRequest oai = new OAIRequest();
        return oai.getRecord(req, version);
      }
    },
    ListIdentifiers {
      @Override
      String doPerform(HttpServletRequest req, HttpServletResponse response, String version) throws Exception {
        OAIRequest oai = new OAIRequest();
        return oai.listRecords(req, true, version);
      }
    },
    ListRecords {
      @Override
      String doPerform(HttpServletRequest req, HttpServletResponse response, String version) throws Exception {
        OAIRequest oai = new OAIRequest();
        return oai.listRecords(req, false, version);
      }
    };

    abstract String doPerform(HttpServletRequest request, HttpServletResponse response, String version) throws Exception;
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
