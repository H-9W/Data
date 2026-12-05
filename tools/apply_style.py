import io, re
html_path = r"D:\域启\app\src\main\assets\portal\index.html"
css_path = r"D:\域启\tools\portal_style.css"
html = io.open(html_path, encoding="utf-8").read()
css = io.open(css_path, encoding="utf-8").read()
start = html.index("<style>") + len("<style>")
end = html.index("</style>")
html = html[:start] + "\n" + css + html[end:]
html = html.replace('<meta name="theme-color" content="#0f766e">',
                    '<meta name="theme-color" content="#0E9F86">\n<meta name="color-scheme" content="light dark">')
io.open(html_path, "w", encoding="utf-8", newline="\n").write(html)
print("css bytes", len(css), "html bytes", len(html))
