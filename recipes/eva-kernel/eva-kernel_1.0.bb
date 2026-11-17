inherit linux-kernel-base deploy

DESCRIPTION = "QTI EVA driver"
LICENSE          = "GPLv2.0-with-linux-syscall-note"
LIC_FILES_CHKSUM = "file://${QTI_METADATA_ROOT}/meta-qti-bsp/files/common-licenses/${LICENSE};md5=8afb6abdac9a14cb18a0d6c9c151e9b4"

PR = "r0"

DEPENDS = "bc-native rsync-native mmrm-kernel synx-kernel"
RDEPENDS:${PN} += "mmrm-kernel synx-kernel"
#DEPENDS = "bc-native rsync-native"

FILESPATH =+ "${WORKSPACE}:"
SRC_URI = "file://vendor/qcom/opensource/eva-kernel/ \
file://vendor/qcom/opensource/mmrm-driver/ \
file://vendor/qcom/opensource/synx-kernel/ \
file://${BASEMACHINE}/eva_load.conf \
file://${BASEMACHINE}/eva_params.conf"
#SRC_URI +=  "file://kernel-6.18/kernel_platform"
#SRC_URI +=  "file://kernel-6.18/out/${KERNEL_DEFCONFIG}"
SRC_URI += "file://vendor/qcom/opensource/eva-kernel/cvp.rules"


S = "${UNPACKDIR}/vendor/qcom/opensource/eva-kernel"
EXT_MODULES = "${@os.path.relpath("${S}","${KERNEL_PLATFORM_PATH}")}"
KERNEL_VERSION = "${KERNEL_ABIVERSION}"
KERNEL_ABIVERSION = "${@get_kernelversion_file("${STAGING_KERNEL_BUILDDIR}")}"
EXTRA_OEMAKE += "TARGET_SUPPORT=${BASEMACHINE}"

# Disable parallel make
PARALLEL_MAKE = "-j1"

do_compile[depends] += "virtual/kernel:do_shared_workdir"

do_compile() {
    echo "WORKDIR path -> " ${UNPACKDIR}
    echo "D path -> " ${D}
    echo "base_libdir path -> " ${base_libdir}
    echo "STAGING_DIR_HOST path -> " ${STAGING_DIR_HOST}
    echo "KERNEL_VERSION -> " ${KERNEL_VERSION}
    echo "COMPONENTS_DIR -> " ${COMPONENTS_DIR}
    echo "KERNEL SYMVERS PATH -> " ${STAGING_KERNEL_BUILDDIR}/Module.symvers
    case "${KERNEL_DEFCONFIG}" in
        *debug_defconfig|*debug-defconfig) eva_ddk_variant=debug-defconfig ;;
        *defconfig) eva_ddk_variant=defconfig ;;
        *) bbfatal "Unsupported EVA DDK variant: ${KERNEL_DEFCONFIG}" ;;
    esac

    cd ${KERNEL_PLATFORM_PATH}
    BUILD_CONFIG=soc-repo/${KERNEL_CONFIG} \
    ENABLE_DDK_BUILD=true \
    TARGET_BOARD_PLATFORM=kalama-le \
    VARIANT=$eva_ddk_variant \
    SUBTARGET_REGEX=eva_modules \
    KO_DIRS="msm/msm-eva.ko" \
    EXTRA_DDK_ARGS="$EXTRA_DDK_ARGS --//build/qcom_build_extensions:qtisocrepo=true" \
    KERNEL_KIT=${WORKSPACE}/kernel-6.18/out/${KERNEL_DEFCONFIG}/dist \
    OUT_DIR=${UNPACKDIR}/kernel-6.18/out/${KERNEL_DEFCONFIG} \
    EXT_MODULES=${EXT_MODULES} \
    ROOTDIR=${UNPACKDIR}/ \
    INPLACE_COMPILE=y \
    MODULE_OUT=${S} \
    KERNEL_UAPI_HEADERS_DIR=${STAGING_KERNEL_BUILDDIR} \
    ./build/build_module.sh

    # The wrapper can otherwise report success after skipping compilation.
    test -s ${S}/msm/msm-eva.ko || bbfatal "DDK did not produce msm/msm-eva.ko"
    test -s ${S}/Module.symvers || bbfatal "DDK did not produce Module.symvers"
}

do_install() {
    install -d ${D}${base_libdir}/modules/${KERNEL_VERSION}
    install -m 0644 ${UNPACKDIR}/${BASEMACHINE}/eva_load.conf -D ${D}${sysconfdir}/modules-load.d/eva_load.conf
    install -m 0644 ${UNPACKDIR}/${BASEMACHINE}/eva_params.conf -D ${D}${sysconfdir}/modprobe.d/eva_params.conf
    install -m 0644 ${S}/msm/msm-eva.ko -D ${D}${base_libdir}/modules/${KERNEL_VERSION}/msm-eva.ko
    install -m 0755 ${S}/Module.symvers -D ${D}${base_libdir}/modules/${KERNEL_VERSION}/Module.symvers
    install -m 0644 ${S}/cvp.rules -D ${D}${sysconfdir}/udev/rules.d/cvp.rules
}

do_deploy() {
# Deploy unstripped kernel modules into ${DEPLOYDIR}/kernel_modules for debugging purposes
    install -d ${DEPLOYDIR}/kernel_modules
    for kmod in $(find ${D} -name "*.ko") ; do
        install -m 0644 $kmod ${DEPLOYDIR}/kernel_modules
    done
}

addtask deploy after do_install before do_package

INSANE_SKIP:${PN} += "installed-vs-shipped"
#FILES_${PN} += "${base_libdir}/modules/*"
FILES:${PN} += "${base_libdir}/modules/*/*.ko"
FILES:${PN}-dev += "/usr/include/*"
do_rm_work[noexec] = "1"
