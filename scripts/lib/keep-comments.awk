# awk -f keep-comments.awk <original> <regenerated> <regenerated>: prints <regenerated> with the one-line XML
# comments of <original> put back, each before the line that followed it there (its anchor, compared without
# indentation). Gradle keeps some comments when it rewrites gradle/verification-metadata.xml and drops others:
# a comment the regenerated file still has is left alone (second pass). Exits 1 if an anchor is gone.
function trim(s) { sub(/^[ \t]+/, "", s); sub(/[ \t\r]+$/, "", s); return s }
function is_comment(t) { return t ~ /^<!--.*-->$/ }
FNR == 1 { pass++ }
pass == 1 {
  t = trim($0)
  if (is_comment(t)) { pending = pending $0 "\n"; next }
  if (pending != "") { anchor[t] = anchor[t] pending; pending = "" }
  next
}
pass == 2 {
  t = trim($0)
  if (is_comment(t)) kept[t] = 1
  next
}
{
  t = trim($0)
  if (t in anchor) {
    n = split(anchor[t], lines, "\n")
    for (i = 1; i <= n; i++) if (lines[i] != "" && !(trim(lines[i]) in kept)) print lines[i]
    delete anchor[t]
  }
  print
}
END {
  lost = 0
  for (t in anchor) { printf "keep-comments: no line \"%s\" any more for:\n%s", t, anchor[t] > "/dev/stderr"; lost = 1 }
  exit lost
}
