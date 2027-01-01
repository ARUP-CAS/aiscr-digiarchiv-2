
package cz.inovatika.arup.digiarchiv.web4;

import java.io.IOException;
import java.io.PrintWriter;
import java.time.Instant;
import java.util.logging.Level;
import java.util.logging.Logger;
import jakarta.servlet.ServletException;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import org.apache.commons.io.IOUtils;
import org.apache.commons.text.StringEscapeUtils;
import org.json.JSONObject;

/**
 *
 * @author alberto
 */
@WebServlet(name = "LoginServlet", urlPatterns = {"/user/*"})
public class LoginServlet extends HttpServlet {

    public static final Logger LOGGER = Logger.getLogger(LoginServlet.class.getName());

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
        response.setContentType("application/json;charset=UTF-8");
        response.setHeader("Cache-Control", "no-cache, no-store, must-revalidate"); // HTTP 1.1
        response.setHeader("Pragma", "no-cache"); // HTTP 1.0
        response.setDateHeader("Expires", 0); // Proxies.

        PrintWriter out = response.getWriter();
        try {
            String action = request.getPathInfo().substring(1);
            if (action != null) {
                Actions actionToDo = Actions.valueOf(action.toUpperCase());
                JSONObject json = actionToDo.doPerform(request, response);
                out.println(json);
            } else {
                out.print("action -> " + StringEscapeUtils.escapeHtml4(action));
            }
        } catch (IOException e1) {
            LOGGER.log(Level.SEVERE, e1.getMessage(), e1);
            response.setStatus(HttpServletResponse.SC_INTERNAL_SERVER_ERROR);
            response.sendError(HttpServletResponse.SC_INTERNAL_SERVER_ERROR, e1.toString());
            out.print(e1.toString());
        } catch (SecurityException e1) {
            LOGGER.log(Level.SEVERE, e1.getMessage(), e1);
            response.setStatus(HttpServletResponse.SC_FORBIDDEN);
        } catch (Exception e1) {
            LOGGER.log(Level.SEVERE, e1.getMessage(), e1);
            response.setStatus(HttpServletResponse.SC_INTERNAL_SERVER_ERROR);
            response.sendError(HttpServletResponse.SC_INTERNAL_SERVER_ERROR, e1.toString());
            out.print(e1.toString());
        }
    }

    public static JSONObject user(HttpServletRequest req) {
        JSONObject ses = (JSONObject) req.getSession().getAttribute("user");
        if (ses != null && !ses.has("error")) {
            return ses;
        } else {
            return new JSONObject();
        }

    }

    public static String userId(HttpServletRequest req) {
        return (String) req.getSession().getAttribute("userid");
    }

    public static String pristupnostSoubor(HttpSession session) {
        JSONObject user = (JSONObject) session.getAttribute("user");
        String pristupnost = "A";
        if (user != null && !user.has("error")) {
            pristupnost = user.getString("pristupnost");
            if ("B".compareToIgnoreCase(pristupnost) < 0 && user.optBoolean("cteni_dokumentu")) {
                pristupnost = "E";
            }
        }
        return pristupnost;
    }

    public static String pristupnost(HttpSession session) {
        JSONObject ses = (JSONObject) session.getAttribute("user");
        String pristupnost = "A";
        if (ses != null && !ses.has("error")) {
            pristupnost = ses.getString("pristupnost");
        }
        return pristupnost;
    } 

    /**
     * Rozhoduje, zda pozadavek smi spoustet indexaci. Povoleny jsou adresy z allowedIP,
     * adresa 127.0.0.1 a prihlaseni uzivatele s pristupnosti alespon indexSecLevel.
     * Adresa IPv6 ::1 povolena neni, pripadne musi byt v allowedIP jako 0:0:0:0:0:0:0:1.
     *
     * @param request servlet request
     * @return true, pokud je indexace povolena
     */
    public static boolean isIndexingAllowed(HttpServletRequest request) {
        boolean isAllowedIP = Options.getInstance().getJSONArray("allowedIP").toList().contains(request.getRemoteAddr());
        boolean isLocalhost = request.getRemoteAddr().startsWith("127.0.0.1");
        String pristupnost = pristupnost(request.getSession());
        String confLevel = Options.getInstance().getString("indexSecLevel", "E");
        LOGGER.log(Level.FINE,
                "pristupnost -> {0}. confLevel -> {1}. isLocalhost -> {2}. isAllowedIP -> {3}. request -> {4}",
                new Object[]{pristupnost, confLevel, isLocalhost, isAllowedIP, request.getRequestURL().toString()});
        return isAllowedIP || isLocalhost || pristupnost.compareTo(confLevel) >= 0;
    }

    public static String organizace(HttpSession session) {
        JSONObject ses = (JSONObject) session.getAttribute("user");
        if (ses != null && !ses.has("error")) {
            return ses.getJSONObject("organizace").getString("id");
        }
        return "";
    }

    public static boolean isLogged(HttpSession session) {
        return session.getAttribute("user") != null;
    }

    public static boolean isLogged(HttpServletRequest req) {
        return req.getSession(false) != null && req.getSession(false).getAttribute("user") != null;
    }

    enum Actions {

        TOKEN {
            @Override
            JSONObject doPerform(HttpServletRequest req, HttpServletResponse resp) throws Exception {

                JSONObject jo = new JSONObject();
                String user = req.getParameter("user");
                String pwd = req.getParameter("pwd");
                jo.put("token", AuthService.getToken(user, pwd));
                return jo;
            }
        },
        ISLOGGED {
            @Override
            JSONObject doPerform(HttpServletRequest req, HttpServletResponse resp) throws Exception {
                int left = (int) Math.round(req.getSession().getMaxInactiveInterval() - (Instant.now().toEpochMilli() - req.getSession().getLastAccessedTime()) * .001);
                boolean expired = left < 0;
                JSONObject jo = new JSONObject();
                try {
                    if (expired || req.getSession(false) == null || req.getSession(false).getAttribute("user") == null) {
                        jo.put("error", "nologged");
                        req.getSession();
                    } else {
                        req.getSession().setMaxInactiveInterval(left);
                        if (Boolean.parseBoolean(req.getParameter("wantsUser"))) {
                            jo = (JSONObject) req.getSession().getAttribute("user");
                            jo.put("remaining", left);
                        } else {
                            jo.put("remaining", left);
                        }
                    }
                } catch (Exception ex) {
                    jo.put("error", ex.toString());
                }
                return jo;
            }
        },
        LOGIN {
            @Override
            JSONObject doPerform(HttpServletRequest req, HttpServletResponse resp) throws Exception {

                JSONObject jo = new JSONObject();
                try {

                    String user = req.getParameter("user");
                    String pwd = req.getParameter("pwd");
                    if (req.getMethod().equals("POST")) {
                        JSONObject js = new JSONObject(IOUtils.toString(req.getInputStream(), "UTF-8"));
                        user = js.getString("user");
                        pwd = js.getString("pwd");
                    }

                    if (user != null) {

                        jo = AuthService.login(user, pwd);
                        if (jo.has("error")) {
                            return jo;
                        }
                        LOGGER.log(Level.FINE, jo.toString(2));
                        // Nove ID session po prihlaseni (ochrana proti session fixation).
                        // Cookie JSESSIONID posila kontejner, nastaveni je ve web.xml.
                        req.getSession();
                        req.changeSessionId();
                        req.getSession().setAttribute("user", jo);
                        req.getSession().setAttribute("userid", jo.getString("ident_cely"));
                        req.getSession().setMaxInactiveInterval(Options.getInstance().getInt("sessionTimeout", 300));

                    } else {
                        req.getSession().setAttribute("user", null);
                        req.getSession().setAttribute("userid", null);
                        jo.put("error", "no name");
                    }

                } catch (Exception ex) {
                    req.getSession().setAttribute("user", null);
                    req.getSession().setAttribute("userid", null);
                    jo.put("error", ex.toString());
                    LOGGER.log(Level.SEVERE, "", ex);
                }
                return jo;

            }
        },
        LOGOUT {
            @Override
            JSONObject doPerform(HttpServletRequest req, HttpServletResponse resp) throws Exception {

                JSONObject jo = new JSONObject();
                try {
                    req.getSession().invalidate();
                    jo.put("msg", "logged out");

                } catch (Exception ex) {
                    jo.put("error", ex.toString());
                }
                resp.setContentType("application/json;charset=UTF-8");
                resp.setHeader("Cache-Control", "no-cache, no-store, must-revalidate"); // HTTP 1.1
                return jo;
            }
        };

        abstract JSONObject doPerform(HttpServletRequest req, HttpServletResponse resp) throws Exception;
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
