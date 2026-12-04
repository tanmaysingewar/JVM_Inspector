#!/bin/sh
set -eu
package_dir=$(CDPATH= cd -- "$(dirname -- "$0")" && pwd)
bin_dir="${JVMINSPECTOR_INSTALL_DIR:-$HOME/.local/bin}"
data_dir="${JVMINSPECTOR_DATA_DIR:-$HOME/.local/share/jvminspector}"
command_path="$bin_dir/jvminspector"
if [ -e "$command_path" ] || [ -L "$command_path" ] || [ -e "$data_dir" ]; then
    echo "An installation already exists. Uninstall it before installing this release." >&2
    exit 1
fi
if [ ! -f "$package_dir/lib/jvminspector.jar" ]; then
    echo "Missing release JAR. Extract the complete release archive first." >&2
    exit 1
fi
mkdir -p "$bin_dir" "$data_dir"
cp -R "$package_dir/bin" "$package_dir/lib" "$package_dir/README.md" "$package_dir/LICENSE" "$data_dir/"
chmod +x "$data_dir/bin/jvminspector"
ln -s "$data_dir/bin/jvminspector" "$command_path"
echo "Installed: $command_path"
case ":$PATH:" in
    *":$bin_dir:"*) echo "Run: jvminspector" ;;
    *) printf 'Add to your shell configuration: export PATH="%s:$PATH"\n' "$bin_dir" ;;
esac
