#!/usr/bin/env python3
"""Fix the customer-comment dependency removed by the guest cart update.

Only CommentController.java is changed; checkout/security and SQL are untouched.
Run with: python3 fix-comment.py /workspaces/mens-store/mens-store
"""
from pathlib import Path
import re
import shutil
import sys
import tempfile

PATTERN = re.compile(r"(?m)^([ \t]*)long\s+owner\s*=\s*accounts\.requireAccountId\(\)\s*;[ \t]*$")
REPLACEMENT = """var auth = org.springframework.security.core.context.SecurityContextHolder.getContext().getAuthentication();
if (auth == null || !(auth.getPrincipal() instanceof com.example.mens_store.config.CustomerPrincipal principal)) {
    throw new org.springframework.security.access.AccessDeniedException("Vui lòng đăng nhập để bình luận");
}
long owner = principal.accountId();"""

def patched(text):
    matches = list(PATTERN.finditer(text))
    if not matches:
        if "long owner = principal.accountId();" in text:
            return text
        raise RuntimeError("Khong tim thay requireAccountId() theo mau du kien. Khong sua file.")
    if len(matches) != 1:
        raise RuntimeError("Co nhieu hon mot cho goi requireAccountId(). Khong sua file.")
    def replace(match):
        indent = match.group(1)
        return indent + REPLACEMENT.replace("\n", "\n" + indent)
    return PATTERN.sub(replace, text, count=1)

def main():
    project = Path(sys.argv[1] if len(sys.argv) > 1 else "/workspaces/mens-store/mens-store").resolve()
    controller = project / "src/main/java/com/example/mens_store/controller/CommentController.java"
    principal = project / "src/main/java/com/example/mens_store/config/CustomerPrincipal.java"
    if not (project / "pom.xml").is_file() or not controller.is_file() or not principal.is_file():
        raise RuntimeError("Khong tim thay du an MENS STORE day du: " + str(project))
    if "accountId()" not in principal.read_text(encoding="utf-8"):
        raise RuntimeError("CustomerPrincipal khong co accountId(). Khong sua file.")
    old = controller.read_text(encoding="utf-8")
    updated = patched(old)
    if updated == old:
        print("CommentController da duoc sua tu truoc. Khong ghi lai.")
        return
    backup = Path(tempfile.mkdtemp(prefix="mens-store-comment-backup-", dir=Path.home())) / "CommentController.java"
    shutil.copy2(controller, backup)
    temp = controller.with_name("CommentController.java.guest-fix.tmp")
    try:
        temp.write_text(updated, encoding="utf-8")
        temp.replace(controller)
    finally:
        temp.unlink(missing_ok=True)
    print("DA SUA:", controller)
    print("SAO LUU:", backup)
    print("Chua build/test. Tiep theo: cd " + str(project) + " && mvn -DskipTests compile")

if __name__ == "__main__":
    try:
        main()
    except Exception as error:
        print("CHUA SUA:", str(error), file=sys.stderr)
        sys.exit(1)
