/* Optional Expo config plugin; copy/vendor from the pinned SDK release only.
 * Set -PycommonRepository to the verified Maven repository in native Gradle builds,
 * and configure matching dependency repository in the app's settings/root project.
 * No activity or native business module is replaced. */
const { withProjectBuildGradle, withAppBuildGradle, createRunOncePlugin } = require('@expo/config-plugins');
const withYCommon = (config, options) => {
  const version = options && options.version;
  if (!/^\d+\.\d+\.\d+(?:-rc\.\d+)?$/.test(version || '')) throw new Error('Pin a YCommon Gradle plugin version');
  config = withProjectBuildGradle(config, mod => {
    if (mod.modResults.language !== 'groovy') throw new Error('YCommon Expo template requires Groovy root build.gradle');
    const marker = '// ycommon-buildscript';
    let text = mod.modResults.contents;
    if (!text.includes(marker)) {
      if (!/\bbuildscript\s*\{/.test(text)) throw new Error('Missing root buildscript block');
      text = text.replace(/\bbuildscript\s*\{/, match => match + '\n' + marker +
        '\n repositories { maven { url = uri(rootProject.findProperty("ycommonRepository") ?: new File(rootProject.projectDir, "../ycommon-maven")) } }' +
        '\n dependencies { classpath("com.yagay.ycommon:common-gradle:' + version + '") }\n');
    } else if (!text.includes('com.yagay.ycommon:common-gradle:' + version + '"')) {
      throw new Error('Update existing YCommon generated Gradle pin explicitly');
    }
    mod.modResults.contents = text;
    return mod;
  });
  return withAppBuildGradle(config, mod => {
    if (mod.modResults.language !== 'groovy') throw new Error('YCommon Expo template requires Groovy app build.gradle');
    const line = "apply plugin: 'com.yagay.ycommon.android'";
    if (!mod.modResults.contents.includes(line)) mod.modResults.contents += '\n' + line + '\n';
    return mod;
  });
};
module.exports = createRunOncePlugin(withYCommon, 'withYCommon', '1.0.0-rc.12');
